package com.cenes.availability.config;

import lombok.extern.slf4j.Slf4j;

import org.apache.kafka.common.TopicPartition;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.ExponentialBackOffWithMaxRetries;

import java.time.Duration;

@Slf4j
@Configuration
public class KafkaErrorHandlerConfig {

    @Bean
    public DefaultErrorHandler kafkaErrorHandler(
            KafkaTemplate<String, String> kafkaTemplate) {

        DeadLetterPublishingRecoverer recoverer =
                new DeadLetterPublishingRecoverer(
                        kafkaTemplate,
                        (record, exception) -> {

                            String dltTopic =
                                    record.topic() + ".DLT";

                            log.error(
                                    "Sending failed Kafka record to DLT: " +
                                            "topic={}, partition={}, offset={}, key={}",
                                    dltTopic,
                                    record.partition(),
                                    record.offset(),
                                    record.key(),
                                    exception
                            );

                            return new TopicPartition(
                                    dltTopic,
                                    record.partition()
                            );
                        }
                );

        // Do not silently recover a record if DLT publishing fails.
        recoverer.setFailIfSendResultIsError(true);

        recoverer.setWaitForSendResultTimeout(
                Duration.ofSeconds(30)
        );

        ExponentialBackOffWithMaxRetries backOff =
                new ExponentialBackOffWithMaxRetries(5);

        backOff.setInitialInterval(1000L);
        backOff.setMultiplier(2.0);
        backOff.setMaxInterval(30000L);

        DefaultErrorHandler errorHandler =
                new DefaultErrorHandler(
                        recoverer,
                        backOff
                );

        // Invalid payloads will not become valid by retrying.
        errorHandler.addNotRetryableExceptions(
                IllegalArgumentException.class
        );

        errorHandler.setRetryListeners(
                (record, exception, deliveryAttempt) -> {

                    log.warn(
                            "Kafka processing failed: " +
                                    "topic={}, partition={}, offset={}, attempt={}",
                            record.topic(),
                            record.partition(),
                            record.offset(),
                            deliveryAttempt,
                            exception
                    );
                }
        );

        errorHandler.setAckAfterHandle(true);

        return errorHandler;
    }
}