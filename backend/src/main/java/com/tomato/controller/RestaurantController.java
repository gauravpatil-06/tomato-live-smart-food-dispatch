package com.tomato.controller;

import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;

import com.tomato.dispatch.DispatchService;
import com.tomato.dto.GeoPointDto;
import com.tomato.dto.LocationUpdateRequest;
import com.tomato.dto.MenuItemDto;
import com.tomato.dto.RestaurantDto;
import com.tomato.entity.MenuItem;
import com.tomato.entity.Order;
import com.tomato.entity.User;
import com.tomato.enums.OrderStatus;
import com.tomato.enums.PaymentStatus;
import com.tomato.enums.UserRole;
import com.tomato.exception.ApiException;
import com.tomato.repository.MenuItemRepository;
import com.tomato.repository.UserRepository;
import com.tomato.security.AuthenticatedUser;
import com.tomato.service.SequenceGeneratorService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/restaurants")
@Tag(name = "Restaurants", description = "Restaurant listing and menu management")
public class RestaurantController {
    private final MongoTemplate mongoTemplate;
    private final UserRepository userRepository;
    private final MenuItemRepository menuItemRepository;
    private final SequenceGeneratorService sequenceGenerator;
    private final DispatchService dispatchService;

    public RestaurantController(MongoTemplate mongoTemplate,
            UserRepository userRepository,
            MenuItemRepository menuItemRepository,
            SequenceGeneratorService sequenceGenerator,
            DispatchService dispatchService) {
        this.mongoTemplate = mongoTemplate;
        this.userRepository = userRepository;
        this.menuItemRepository = menuItemRepository;
        this.sequenceGenerator = sequenceGenerator;
        this.dispatchService = dispatchService;
    }

    @GetMapping
    @Operation(summary = "List registered restaurants with their available menus")
    public ResponseEntity<List<RestaurantDto>> listRestaurants() {
        List<User> restaurants = mongoTemplate.find(
                Query.query(Criteria.where("role").is(UserRole.RESTAURANT)),
                User.class);
        List<RestaurantDto> result = restaurants.stream().map(r -> {
            RestaurantDto dto = new RestaurantDto();
            dto.setId(r.getId());
            dto.setName(r.getName());
            dto.setEmail(r.getEmail());
            if (r.getDefaultLocation() != null) {
                dto.setLocation(new GeoPointDto(r.getDefaultLocation().getY(), r.getDefaultLocation().getX()));
            }
            List<MenuItemDto> menu = menuItemRepository.findByRestaurantIdAndAvailableTrue(r.getId())
                    .stream().map(this::toDto).toList();
            dto.setMenu(menu);
            return dto;
        }).toList();
        return ResponseEntity.ok(result);
    }

    @GetMapping("/public")
    @Operation(summary = "List public branded restaurants and available menus without exposing owner emails")
    public ResponseEntity<List<RestaurantDto>> listPublicRestaurants()
    {
        List<User> restaurants = mongoTemplate.find(
                Query.query(Criteria.where("role").is(UserRole.RESTAURANT)),
                User.class
        );
        List<RestaurantDto> result = restaurants.stream()
                .filter(r -> !isHiddenFromPublicDiscovery(r))
                .map(r ->
                {
                    List<MenuItemDto> menu = menuItemRepository.findByRestaurantIdAndAvailableTrue(r.getId())
                            .stream().map(this::toDto).toList();
                    if (menu.isEmpty())
                    {
                        return null;
                    }
                    RestaurantDto dto = new RestaurantDto();
                    dto.setId(r.getId());
                    dto.setName(r.getName());
                    // Do not expose owner emails in the public catalog endpoint.
                    if (r.getDefaultLocation() != null)
                    {
                        dto.setLocation(new GeoPointDto(r.getDefaultLocation().getY(), r.getDefaultLocation().getX()));
                    }
                    dto.setMenu(menu);
                    return dto;
                })
                .filter(java.util.Objects::nonNull)
                .toList();
        return ResponseEntity.ok(result);
    }

    private boolean isHiddenFromPublicDiscovery(User restaurant)
    {
        String email = restaurant.getEmail() != null ? restaurant.getEmail().toLowerCase() : "";
        String name = restaurant.getName() != null ? restaurant.getName().toLowerCase() : "";
        if (email.endsWith("@tomato.local") || name.startsWith("eval restaurant"))
        {
            return true;
        }
        // Keep unbranded personal restaurant account #6 intact in MongoDB, but do not feature it publicly.
        return Long.valueOf(6L).equals(restaurant.getId());
    }

    @GetMapping("/{id}/menu")
    @Operation(summary = "List menu items for a restaurant")
    public ResponseEntity<List<MenuItemDto>> getMenu(@PathVariable("id") Long restaurantId) {
        User restaurant = userRepository.findById(restaurantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Restaurant not found: " + restaurantId));
        if (restaurant.getRole() != UserRole.RESTAURANT) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "User is not a restaurant: " + restaurantId);
        }
        List<MenuItemDto> menu = menuItemRepository.findByRestaurantId(restaurantId)
                .stream().map(this::toDto).toList();
        return ResponseEntity.ok(menu);
    }

    @PostMapping("/{id}/location")
    @Operation(summary = "Set pickup coordinates for a restaurant and retry eligible unassigned READY orders")
    public ResponseEntity<GeoPointDto> updateRestaurantLocation(
            @PathVariable("id") Long restaurantId,
            @Valid @RequestBody LocationUpdateRequest request,
            @AuthenticationPrincipal AuthenticatedUser actor)
    {
        if (actor.getRole() != UserRole.ADMIN)
        {
            if (actor.getRole() != UserRole.RESTAURANT || !actor.getId().equals(restaurantId))
            {
                throw new ApiException(HttpStatus.FORBIDDEN,
                        "Only the owning restaurant or admin can update restaurant coordinates");
            }
        }
        User restaurant = userRepository.findById(restaurantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Restaurant not found: " + restaurantId));
        if (restaurant.getRole() != UserRole.RESTAURANT)
        {
            throw new ApiException(HttpStatus.BAD_REQUEST, "User is not a restaurant: " + restaurantId);
        }

        GeoJsonPoint point = new GeoJsonPoint(request.getLng(), request.getLat());
        mongoTemplate.updateFirst(
                Query.query(Criteria.where("_id").is(restaurantId)),
                new Update().set("defaultLocation", point),
                User.class
        );

        // Safely retry any existing unassigned READY paid orders missing pickup coordinates.
        List<Order> waitingOrders = mongoTemplate.find(
                Query.query(Criteria.where("restaurantId").is(restaurantId)
                        .and("status").is(OrderStatus.READY)
                        .and("paymentStatus").is(PaymentStatus.SUCCEEDED)
                        .and("riderId").is(null)),
                Order.class
        );
        for (Order order : waitingOrders)
        {
            if (order.getRestaurantLocation() == null)
            {
                mongoTemplate.updateFirst(
                        Query.query(Criteria.where("_id").is(order.getId()).and("restaurantLocation").is(null)),
                        new Update().set("restaurantLocation", point),
                        Order.class
                );
            }
            dispatchService.retryDispatchIfEligible(order.getId());
        }

        return ResponseEntity.ok(new GeoPointDto(request.getLat(), request.getLng()));
    }

    @PostMapping("/menu")
    @Operation(summary = "Add a menu item for the authenticated restaurant")
    public ResponseEntity<MenuItemDto> addMenuItem(@Valid @RequestBody MenuItemDto request,
            @AuthenticationPrincipal AuthenticatedUser actor) {
        Long targetRestaurantId;
        if (actor.getRole() == UserRole.RESTAURANT) {
            targetRestaurantId = actor.getId();
        } else if (actor.getRole() == UserRole.ADMIN && request.getRestaurantId() != null) {
            targetRestaurantId = request.getRestaurantId();
        } else {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only restaurants can add menu items");
        }

        MenuItem item = new MenuItem();
        item.setId(sequenceGenerator.generateSequence("menu_items"));
        item.setRestaurantId(targetRestaurantId);
        item.setName(request.getName().trim());
        item.setDescription(request.getDescription());
        item.setCategory(request.getCategory() != null ? request.getCategory().trim() : "Mains");
        item.setPrice(request.getPrice().setScale(2, RoundingMode.HALF_UP));
        item.setAvailable(request.isAvailable());
        item.setCreatedAt(Instant.now());

        return ResponseEntity.status(HttpStatus.CREATED).body(toDto(menuItemRepository.save(item)));
    }

    private MenuItemDto toDto(MenuItem item) {
        MenuItemDto dto = new MenuItemDto();
        dto.setId(item.getId());
        dto.setRestaurantId(item.getRestaurantId());
        dto.setName(item.getName());
        dto.setDescription(item.getDescription());
        dto.setCategory(item.getCategory());
        dto.setPrice(item.getPrice());
        dto.setAvailable(item.isAvailable());
        return dto;
    }
}
