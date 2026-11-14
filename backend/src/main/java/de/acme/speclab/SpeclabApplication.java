package de.acme.speclab;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import de.acme.speclab.spec.application.ActorHandoffProperties;

// @EnableAsync: Stufe 2 (Task 4) führt mit DemoSimulationService.runPhases(...) die erste @Async-
// Methode der Anwendung ein. Ohne dieses Flag hier bliebe @Async in der echten (nicht-Test-)
// Anwendung wirkungslos - Spring würde die Methode einfach synchron aufrufen.
// @EnableScheduling: Task 7 (workflow timeout job) is the first @Scheduled method. The job itself is gated
// by workflow.enabled, so it stays off by default.
@EnableAsync
@EnableScheduling
@EnableConfigurationProperties(ActorHandoffProperties.class)
@SpringBootApplication
public class SpeclabApplication {
    public static void main(String[] args) {
        SpringApplication.run(SpeclabApplication.class, args);
    }
}
