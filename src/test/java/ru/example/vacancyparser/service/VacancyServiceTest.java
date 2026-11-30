
package ru.example.vacancyparser.service;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.micrometer.tracing.Tracer;
import org.junit.jupiter.api.Test;
import ru.example.vacancyparser.repository.VacancyRepository;

import static org.mockito.Mockito.*;

class VacancyServiceTest {

    @Test
    void serviceCanBeCreated() {
        VacancyRepository repository = mock(VacancyRepository.class);
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        Tracer tracer = mock(Tracer.class);

        when(repository.count()).thenReturn(0L);

        VacancyService service = new VacancyService(
                repository,
                meterRegistry,
                tracer
        );

        service.init();
        service.shutdown();

        verify(repository).count();
    }
}
