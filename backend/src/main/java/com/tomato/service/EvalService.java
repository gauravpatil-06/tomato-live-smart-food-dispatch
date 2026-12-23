package com.tomato.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.tomato.config.AppProperties;
import com.tomato.dto.EvalActorsRequest;
import com.tomato.dto.EvalActorsResponse;
import com.tomato.entity.User;
import com.tomato.enums.UserRole;
import com.tomato.exception.ApiException;
import com.tomato.location.RiderLocationService;
import com.tomato.repository.UserRepository;
import com.tomato.security.JwtService;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class EvalService
{
    private final AppProperties appProperties;
    private final UserRepository userRepository;
    private final SequenceGeneratorService sequenceGenerator;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RiderLocationService riderLocationService;

    public EvalService(AppProperties appProperties,
                       UserRepository userRepository,
                       SequenceGeneratorService sequenceGenerator,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       RiderLocationService riderLocationService)
    {
        this.appProperties = appProperties;
        this.userRepository = userRepository;
        this.sequenceGenerator = sequenceGenerator;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.riderLocationService = riderLocationService;
    }

    public EvalActorsResponse createActors(EvalActorsRequest request)
    {
        if (!appProperties.getEval().isMode())
        {
            throw new ApiException(HttpStatus.FORBIDDEN, "Evaluation mode is disabled");
        }

        double baseLat = request.getNear().getLat();
        double baseLng = request.getNear().getLng();
        Instant now = Instant.now();
        String randomPasswordHash = passwordEncoder.encode(UUID.randomUUID().toString());
        String batchTag = UUID.randomUUID().toString().substring(0, 8);

        List<EvalActorsResponse.RiderActor> riders = new ArrayList<>();
        for (int i = 0; i < request.getRiders(); i++)
        {
            long id = sequenceGenerator.generateSequence("users");
            User rider = new User();
            rider.setId(id);
            rider.setName("Eval Rider " + id);
            rider.setEmail("eval-rider-" + batchTag + "-" + id + "@tomato.local");
            rider.setPasswordHash(randomPasswordHash);
            rider.setRole(UserRole.RIDER);
            rider.setRiderCapacity(request.getRiderCapacity());
            rider.setActiveAssignmentsCount(0);
            rider.setCreatedAt(now);
            User saved = userRepository.save(rider);

            // Spread riders slightly around the requested coordinates so nearest selection is deterministic.
            double offset = 0.0005 * (i + 1);
            riderLocationService.upsertLocationInternal(saved.getId(), baseLat + offset, baseLng + offset, now);

            String token = jwtService.generateToken(saved);
            riders.add(new EvalActorsResponse.RiderActor(saved.getId(), token, saved.getRiderCapacity()));
        }

        List<EvalActorsResponse.SimpleActor> restaurants = new ArrayList<>();
        for (int i = 0; i < request.getRestaurants(); i++)
        {
            long id = sequenceGenerator.generateSequence("users");
            User restaurant = new User();
            restaurant.setId(id);
            restaurant.setName("Eval Restaurant " + id);
            restaurant.setEmail("eval-restaurant-" + batchTag + "-" + id + "@tomato.local");
            restaurant.setPasswordHash(randomPasswordHash);
            restaurant.setRole(UserRole.RESTAURANT);
            restaurant.setRiderCapacity(0);
            restaurant.setActiveAssignmentsCount(0);
            restaurant.setDefaultLocation(new GeoJsonPoint(baseLng, baseLat));
            restaurant.setCreatedAt(now);
            User saved = userRepository.save(restaurant);

            String token = jwtService.generateToken(saved);
            restaurants.add(new EvalActorsResponse.SimpleActor(saved.getId(), token));
        }

        List<EvalActorsResponse.SimpleActor> customers = new ArrayList<>();
        for (int i = 0; i < request.getCustomers(); i++)
        {
            long id = sequenceGenerator.generateSequence("users");
            User customer = new User();
            customer.setId(id);
            customer.setName("Eval Customer " + id);
            customer.setEmail("eval-customer-" + batchTag + "-" + id + "@tomato.local");
            customer.setPasswordHash(randomPasswordHash);
            customer.setRole(UserRole.CUSTOMER);
            customer.setRiderCapacity(0);
            customer.setActiveAssignmentsCount(0);
            customer.setCreatedAt(now);
            User saved = userRepository.save(customer);

            String token = jwtService.generateToken(saved);
            customers.add(new EvalActorsResponse.SimpleActor(saved.getId(), token));
        }

        return new EvalActorsResponse(riders, restaurants, customers);
    }
}
