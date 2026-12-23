package com.tomato;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import com.tomato.config.AppProperties;
import com.tomato.controller.EvalController;
import com.tomato.controller.HealthController;
import com.tomato.controller.RiderController;
import com.tomato.dispatch.DispatchService;
import com.tomato.dto.EvalActorsResponse;
import com.tomato.dto.RiderOfferItemDto;
import com.tomato.dto.RiderOffersResponse;
import com.tomato.entity.User;
import com.tomato.enums.UserRole;
import com.tomato.exception.GlobalExceptionHandler;
import com.tomato.location.RiderLocationService;
import com.tomato.security.JwtAuthenticationFilter;
import com.tomato.security.JwtService;
import com.tomato.security.SecurityConfig;
import com.tomato.service.EvalService;
import com.tomato.tracking.TrackingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = {HealthController.class, EvalController.class, RiderController.class})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class, AppProperties.class,
        GlobalExceptionHandler.class})
@TestPropertySource(properties = {
        "app.jwt.secret=mockmvc-test-secret-key-at-least-32-bytes-long",
        "app.jwt.expiration-ms=3600000"
})
class ApiContractMockMvcTest
{
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private EvalService evalService;

    @MockitoBean
    private RiderLocationService riderLocationService;

    @MockitoBean
    private DispatchService dispatchService;

    @MockitoBean
    private TrackingService trackingService;

    @MockitoBean
    private org.springframework.data.mongodb.core.MongoTemplate mongoTemplate;

    @Test
    void healthEndpointIsPublicAndReturnsUp() throws Exception
    {
        com.mongodb.client.MongoDatabase mockDb = org.mockito.Mockito.mock(com.mongodb.client.MongoDatabase.class);
        when(mongoTemplate.getDb()).thenReturn(mockDb);
        when(mockDb.getName()).thenReturn("tomato_live");
        when(mockDb.runCommand(any(org.bson.Document.class)))
                .thenReturn(new org.bson.Document("ok", 1.0));

        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.service").value("tomato-live"))
                .andExpect(jsonPath("$.database.status").value("UP"))
                .andExpect(jsonPath("$.database.name").value("tomato_live"));
    }

    @Test
    void protectedEndpointRejectsMissingJwtWith401() throws Exception
    {
        mockMvc.perform(get("/api/riders/1/offers"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void riderOffersReturnsExactJsonContract() throws Exception
    {
        User rider = new User();
        rider.setId(15L);
        rider.setEmail("rider15@test.com");
        rider.setRole(UserRole.RIDER);
        String token = jwtService.generateToken(rider);

        when(dispatchService.getOffersForRider(eq(15L), any()))
                .thenReturn(new RiderOffersResponse(List.of(new RiderOfferItemDto(10L, 101L))));

        mockMvc.perform(get("/api/riders/15/offers")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.offers[0].offer_id").value(10))
                .andExpect(jsonPath("$.offers[0].order_id").value(101));
    }

    @Test
    void riderRejectOfferEndpointWorks() throws Exception
    {
        User rider = new User();
        rider.setId(15L);
        rider.setEmail("rider15@test.com");
        rider.setRole(UserRole.RIDER);
        String token = jwtService.generateToken(rider);

        when(dispatchService.rejectOffer(eq(15L), eq(10L), any()))
                .thenReturn(java.util.Map.of("offer_id", 10L, "order_id", 101L, "status", "REJECTED"));

        mockMvc.perform(post("/api/riders/15/offers/10/reject")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.offer_id").value(10))
                .andExpect(jsonPath("$.status").value("REJECTED"));
    }

    @Test
    void riderLocationRejectsOutOfRangeLatitude() throws Exception
    {
        User rider = new User();
        rider.setId(15L);
        rider.setEmail("rider15@test.com");
        rider.setRole(UserRole.RIDER);
        String token = jwtService.generateToken(rider);

        mockMvc.perform(post("/api/riders/15/location")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lat\":95.0,\"lng\":73.8567}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
    }

    @Test
    void evalActorsEndpointReturnsExactJsonStructure() throws Exception
    {
        EvalActorsResponse response = new EvalActorsResponse(
                List.of(new EvalActorsResponse.RiderActor(1L, "r-jwt", 2)),
                List.of(new EvalActorsResponse.SimpleActor(2L, "rest-jwt")),
                List.of(new EvalActorsResponse.SimpleActor(3L, "cust-jwt"))
        );
        when(evalService.createActors(any())).thenReturn(response);

        mockMvc.perform(post("/api/eval/actors")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"riders\":1,\"restaurants\":1,\"customers\":1,\"near\":{\"lat\":18.5204,\"lng\":73.8567},\"rider_capacity\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.riders[0].id").value(1))
                .andExpect(jsonPath("$.riders[0].token").value("r-jwt"))
                .andExpect(jsonPath("$.riders[0].capacity").value(2))
                .andExpect(jsonPath("$.restaurants[0].id").value(2))
                .andExpect(jsonPath("$.customers[0].id").value(3));
    }
}
