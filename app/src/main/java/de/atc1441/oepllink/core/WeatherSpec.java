package de.atc1441.oepllink.core;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * A forecast in the plain form the cards read: temperatures in kelvin, wind in kilometres per
 * hour, and a condition code per entry.
 * <p>
 * Kelvin looks odd for something that is drawn in degrees, and it is kept because it is a whole
 * number that needs no sign and no unit decided at the point it is written down: the card turns
 * it into celsius or fahrenheit when it draws it, by what the settings say at that moment, so
 * changing the unit does not go back through the forecast.
 */
public class WeatherSpec {
    /** When this forecast was fetched, as a unix timestamp in seconds. */
    private int timestamp;
    @Nullable
    private String location;
    private int currentTemp;        // kelvin
    private int currentConditionCode = 3200;
    @Nullable
    private String currentCondition;
    private int currentHumidity;
    private int todayMaxTemp;       // kelvin
    private int todayMinTemp;       // kelvin
    private float windSpeed;        // km/h
    private int windDirection;      // degrees the wind comes from
    private int sunRise;            // unix seconds
    private int sunSet;             // unix seconds
    private int moonPhase;          // degrees, 0 to 360
    private float latitude;
    private float longitude;
    private int feelsLikeTemp;      // kelvin
    private final List<Daily> forecasts = new ArrayList<>();
    private final List<Hourly> hourly = new ArrayList<>();

    public int getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(final int timestamp) {
        this.timestamp = timestamp;
    }

    @Nullable
    public String getLocation() {
        return location;
    }

    public void setLocation(@Nullable final String location) {
        this.location = location;
    }

    public int getCurrentTemp() {
        return currentTemp;
    }

    public void setCurrentTemp(final int currentTemp) {
        this.currentTemp = currentTemp;
    }

    public int getCurrentConditionCode() {
        return currentConditionCode;
    }

    public void setCurrentConditionCode(final int code) {
        this.currentConditionCode = code;
    }

    @Nullable
    public String getCurrentCondition() {
        return currentCondition;
    }

    public void setCurrentCondition(@Nullable final String condition) {
        this.currentCondition = condition;
    }

    public int getCurrentHumidity() {
        return currentHumidity;
    }

    public void setCurrentHumidity(final int humidity) {
        this.currentHumidity = humidity;
    }

    public int getTodayMaxTemp() {
        return todayMaxTemp;
    }

    public void setTodayMaxTemp(final int temp) {
        this.todayMaxTemp = temp;
    }

    public int getTodayMinTemp() {
        return todayMinTemp;
    }

    public void setTodayMinTemp(final int temp) {
        this.todayMinTemp = temp;
    }

    public float getWindSpeed() {
        return windSpeed;
    }

    public void setWindSpeed(final float windSpeed) {
        this.windSpeed = windSpeed;
    }

    public int getWindDirection() {
        return windDirection;
    }

    public void setWindDirection(final int windDirection) {
        this.windDirection = windDirection;
    }

    public int getSunRise() {
        return sunRise;
    }

    public void setSunRise(final int sunRise) {
        this.sunRise = sunRise;
    }

    public int getSunSet() {
        return sunSet;
    }

    public void setSunSet(final int sunSet) {
        this.sunSet = sunSet;
    }

    public int getMoonPhase() {
        return moonPhase;
    }

    public void setMoonPhase(final int moonPhase) {
        this.moonPhase = moonPhase;
    }

    public float getLatitude() {
        return latitude;
    }

    public void setLatitude(final float latitude) {
        this.latitude = latitude;
    }

    public float getLongitude() {
        return longitude;
    }

    public void setLongitude(final float longitude) {
        this.longitude = longitude;
    }

    public int getFeelsLikeTemp() {
        return feelsLikeTemp;
    }

    public void setFeelsLikeTemp(final int temp) {
        this.feelsLikeTemp = temp;
    }

    public List<Daily> getForecasts() {
        return forecasts;
    }

    public void setForecasts(final List<Daily> days) {
        forecasts.clear();
        if (days != null) {
            forecasts.addAll(days);
        }
    }

    public List<Hourly> getHourly() {
        return hourly;
    }

    public void setHourly(final List<Hourly> hours) {
        hourly.clear();
        if (hours != null) {
            hourly.addAll(hours);
        }
    }

    /**
     * Whether it is night where this forecast is from. Falls back to "day" when the place did
     * not say when the sun comes up, because a card drawn with night icons at noon is worse
     * than one drawn with day icons at midnight.
     */
    public boolean isCurrentTimeNight() {
        if (sunRise <= 0 || sunSet <= 0) {
            return false;
        }
        final long now = System.currentTimeMillis() / 1000L;
        return now < sunRise || now >= sunSet;
    }

    /** One day of the forecast. */
    public static class Daily {
        private int minTemp;        // kelvin
        private int maxTemp;        // kelvin
        private int conditionCode;
        private int humidity;
        private float windSpeed;    // km/h
        private int windDirection;

        public int getMinTemp() {
            return minTemp;
        }

        public void setMinTemp(final int minTemp) {
            this.minTemp = minTemp;
        }

        public int getMaxTemp() {
            return maxTemp;
        }

        public void setMaxTemp(final int maxTemp) {
            this.maxTemp = maxTemp;
        }

        public int getConditionCode() {
            return conditionCode;
        }

        public void setConditionCode(final int code) {
            this.conditionCode = code;
        }

        public int getHumidity() {
            return humidity;
        }

        public void setHumidity(final int humidity) {
            this.humidity = humidity;
        }

        public float getWindSpeed() {
            return windSpeed;
        }

        public void setWindSpeed(final float windSpeed) {
            this.windSpeed = windSpeed;
        }

        public int getWindDirection() {
            return windDirection;
        }

        public void setWindDirection(final int windDirection) {
            this.windDirection = windDirection;
        }
    }

    /** One hour of the forecast. */
    public static class Hourly {
        private int timestamp;      // unix seconds
        private int temp;           // kelvin
        private int conditionCode;
        private int humidity;
        private float windSpeed;
        private int windDirection;

        public int getTimestamp() {
            return timestamp;
        }

        public void setTimestamp(final int timestamp) {
            this.timestamp = timestamp;
        }

        public int getTemp() {
            return temp;
        }

        public void setTemp(final int temp) {
            this.temp = temp;
        }

        public int getConditionCode() {
            return conditionCode;
        }

        public void setConditionCode(final int code) {
            this.conditionCode = code;
        }

        public int getHumidity() {
            return humidity;
        }

        public void setHumidity(final int humidity) {
            this.humidity = humidity;
        }

        public float getWindSpeed() {
            return windSpeed;
        }

        public void setWindSpeed(final float windSpeed) {
            this.windSpeed = windSpeed;
        }

        public int getWindDirection() {
            return windDirection;
        }

        public void setWindDirection(final int windDirection) {
            this.windDirection = windDirection;
        }
    }
}
