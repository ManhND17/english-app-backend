package com.example.english_app.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/** FSRS memory model of words (adaptive v2 §3.1). */
@Getter
@Setter
@Validated
@Component
@ConfigurationProperties(prefix = "adaptive.fsrs")
public class AdaptiveFsrsProperties {

    /** Recall probability at which a word comes due; 0.9 makes the interval equal to the stability. */
    @DecimalMin("0.7")
    @DecimalMax("0.97")
    private double desiredRetention = 0.9;

    @Min(1)
    private int maximumIntervalDays = 3650;

    /** Published FSRS-5 default parameters w0–w18; replace with parameters optimized on this app's reviews. */
    @Size(min = 19, max = 19)
    private double[] weights = {
            0.40255, 1.18385, 3.173, 15.69105, 7.1949, 0.5345, 1.4604, 0.0046, 1.54575, 0.1192,
            1.01925, 1.9395, 0.11, 0.29605, 2.2698, 0.2315, 2.9898, 0.51655, 0.6621};
}
