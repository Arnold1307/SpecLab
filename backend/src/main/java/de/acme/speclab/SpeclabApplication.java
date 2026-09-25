package de.acme.speclab;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

// @EnableAsync: Stufe 2 (Task 4) führt mit DemoSimulationService.runPhases(...) die erste @Async-
// Methode der Anwendung ein. Ohne dieses Flag hier bliebe @Async in der echten (nicht-Test-)
// Anwendung wirkungslos - Spring würde die Methode einfach synchron aufrufen.
@EnableAsync
@SpringBootApplication
public class SpeclabApplication {
    public static void main(String[] args) {
        SpringApplication.run(SpeclabApplication.class, args);
    }
}
