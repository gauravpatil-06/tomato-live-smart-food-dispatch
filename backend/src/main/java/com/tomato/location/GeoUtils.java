package com.tomato.location;

import com.tomato.enums.OrderStatus;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;

public final class GeoUtils
{
    private static final double EARTH_RADIUS_KM = 6371.0;

    private GeoUtils()
    {
    }

    /**
     * Computes great-circle distance in kilometers between two coordinates using Haversine formula.
     */
    public static double haversineKm(double lat1, double lng1, double lat2, double lng2)
    {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return EARTH_RADIUS_KM * c;
    }

    /**
     * Estimates ETA in minutes based on straight-line Haversine distance and assumed constant urban speed.
     * Note: This simplified model does not account for road network detours or live traffic.
     */
    public static Integer estimateEtaMinutes(OrderStatus status,
                                             double riderLat,
                                             double riderLng,
                                             GeoJsonPoint restaurantLocation,
                                             GeoJsonPoint deliveryLocation,
                                             double averageSpeedKmh)
    {
        if (status == OrderStatus.DELIVERED)
        {
            return 0;
        }
        if (status == OrderStatus.CANCELLED || averageSpeedKmh <= 0)
        {
            return null;
        }

        double totalDistanceKm = 0.0;
        if (status == OrderStatus.PICKED_UP)
        {
            if (deliveryLocation == null)
            {
                return null;
            }
            totalDistanceKm = haversineKm(riderLat, riderLng, deliveryLocation.getY(), deliveryLocation.getX());
        }
        else if (restaurantLocation != null && deliveryLocation != null)
        {
            totalDistanceKm = haversineKm(riderLat, riderLng, restaurantLocation.getY(), restaurantLocation.getX())
                    + haversineKm(restaurantLocation.getY(), restaurantLocation.getX(),
                    deliveryLocation.getY(), deliveryLocation.getX());
        }
        else if (deliveryLocation != null)
        {
            totalDistanceKm = haversineKm(riderLat, riderLng, deliveryLocation.getY(), deliveryLocation.getX());
        }
        else if (restaurantLocation != null)
        {
            totalDistanceKm = haversineKm(riderLat, riderLng, restaurantLocation.getY(), restaurantLocation.getX());
        }
        else
        {
            return null;
        }

        double minutes = (totalDistanceKm / averageSpeedKmh) * 60.0;
        return Math.max(1, (int) Math.ceil(minutes));
    }
}
