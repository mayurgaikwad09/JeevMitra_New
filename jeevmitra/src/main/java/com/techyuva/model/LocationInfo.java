package com.techyuva.model;

/**
 * Represents a detected geographic location and its reverse-geocoded readable address.
 */
public class LocationInfo {

    private double latitude;
    private double longitude;
    private String city;
    private String state;
    private String country;
    private String formattedAddress;

    public LocationInfo() {
    }

    public LocationInfo(
            double latitude,
            double longitude,
            String city,
            String state,
            String country,
            String formattedAddress
    ) {
        this.latitude = latitude;
        this.longitude = longitude;
        this.city = city;
        this.state = state;
        this.country = country;
        this.formattedAddress = formattedAddress;
    }

    public double getLatitude() {
        return latitude;
    }

    public void setLatitude(double latitude) {
        this.latitude = latitude;
    }

    public double getLongitude() {
        return longitude;
    }

    public void setLongitude(double longitude) {
        this.longitude = longitude;
    }

    public String getCity() {
        return city;
    }

    public void setCity(String city) {
        this.city = city;
    }

    public String getState() {
        return state;
    }

    public void setState(String state) {
        this.state = state;
    }

    public String getCountry() {
        return country;
    }

    public void setCountry(String country) {
        this.country = country;
    }

    public String getFormattedAddress() {
        return formattedAddress;
    }

    public void setFormattedAddress(String formattedAddress) {
        this.formattedAddress = formattedAddress;
    }

    @Override
    public String toString() {
        return "LocationInfo{latitude=" + latitude
                + ", longitude=" + longitude
                + ", formattedAddress='" + formattedAddress + "'}";
    }
}
