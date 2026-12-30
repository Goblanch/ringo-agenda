package com.goblanch.ringo.core.brain;

import com.goblanch.ringo.core.reminder.DueReminder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;

// Cliente HTTP para el notify server del brain
@Component
public class BrainClient {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    // Un timeout mientras que el cerebro sigue enviando causaría un recordatorio duplicado
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(30);

    private final RestClient restClient;

    public BrainClient(RestClient.Builder builder, @Value("${ringo.brain.url}") String brainUrl) {
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(READ_TIMEOUT);

        this.restClient = builder
                .baseUrl(brainUrl)
                .requestFactory(requestFactory)
                .build();
    }

    public void notify(DueReminder reminder){
        restClient.post()
                .uri("/notify")
                .body(reminder)
                .retrieve()
                .toBodilessEntity();
    }
}
