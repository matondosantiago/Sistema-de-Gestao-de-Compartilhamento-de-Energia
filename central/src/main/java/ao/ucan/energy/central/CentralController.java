package ao.ucan.energy.central;

import ao.ucan.energy.central.domain.CentralState;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/central")
public class CentralController {
    private final CentralService service;

    public CentralController(CentralService service) {
        this.service = service;
    }

    @GetMapping
    public CentralState get() {
        return service.current();
    }

    @PutMapping
    public CentralState put(@Valid @RequestBody CentralConfigRequest request) {
        return service.configure(request);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail invalid(IllegalArgumentException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }
}
