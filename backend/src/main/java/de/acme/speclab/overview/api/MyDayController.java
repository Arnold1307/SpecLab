package de.acme.speclab.overview.api;

import de.acme.speclab.overview.application.MyDayService;
import de.acme.speclab.persona.CurrentPersona;
import org.springframework.web.bind.annotation.*;

@RestController
class MyDayController {
    private final MyDayService myDay;
    private final CurrentPersona persona;

    MyDayController(MyDayService myDay, CurrentPersona persona) {
        this.myDay = myDay;
        this.persona = persona;
    }

    @GetMapping("/api/my-day")
    Dtos.MyDayView myDay() {
        return myDay.forPersona(persona.get());
    }
}
