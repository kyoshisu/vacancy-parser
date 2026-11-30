
package ru.example.vacancyparser.benchmark;

import org.openjdk.jmh.annotations.*;
import ru.example.vacancyparser.model.Vacancy;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MILLISECONDS)
@Warmup(iterations = 1, time = 1)
@Measurement(iterations = 2, time = 1)
@Fork(1)
@State(Scope.Thread)
public class VacancyProcessingBenchmark {

    private List<Vacancy> vacancies;

    private static final Comparator<Vacancy> DATE_COMPARATOR =
            Comparator.comparing(Vacancy::getPublishedDate).reversed();

    @Setup(Level.Trial)
    public void setup() {
        vacancies = new ArrayList<>();

        for (int i = 0; i < 5000; i++) {
            double salary = i % 5 == 0 ? 0 : 80000 + (i % 150000);

            vacancies.add(new Vacancy(
                    "Java Developer",
                    "Company " + (i % 100),
                    salary,
                    "Moscow",
                    LocalDate.of(2025, 1, 1).plusDays(i % 365)
            ));
        }
    }

    @Benchmark
    public List<Vacancy> forLoop() {
        List<Vacancy> result = new ArrayList<>();

        for (Vacancy vacancy : vacancies) {
            if (vacancy.getSalary() > 0) {
                result.add(vacancy);
            }
        }

        result.sort(DATE_COMPARATOR);
        return result;
    }

    @Benchmark
    public List<Vacancy> stream() {
        return vacancies.stream()
                .filter(v -> v.getSalary() > 0)
                .sorted(DATE_COMPARATOR)
                .collect(Collectors.toList());
    }

    @Benchmark
    public List<Vacancy> parallelStream() {
        return vacancies.parallelStream()
                .filter(v -> v.getSalary() > 0)
                .sorted(DATE_COMPARATOR)
                .collect(Collectors.toList());
    }
}
