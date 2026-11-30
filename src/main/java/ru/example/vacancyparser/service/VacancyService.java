
package ru.example.vacancyparser.service;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import ru.example.vacancyparser.model.Vacancy;
import ru.example.vacancyparser.repository.VacancyRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Random;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

@Service
public class VacancyService {

    private final VacancyRepository repository;
    private final MeterRegistry meterRegistry;
    private final Tracer tracer;

    private final ExecutorService executorService = Executors.newFixedThreadPool(4);
    private final Random random = new Random();

    private final BlockingQueue<String> logQueue = new LinkedBlockingQueue<>(100);

    private final Timer parsingDuration;
    private final Counter parsingSuccess;
    private final Counter parsingErrors;

    private final AtomicLong databaseRecords = new AtomicLong(0);

    public VacancyService(
            VacancyRepository repository,
            MeterRegistry meterRegistry,
            Tracer tracer
    ) {
        this.repository = repository;
        this.meterRegistry = meterRegistry;
        this.tracer = tracer;

        this.parsingDuration = Timer.builder("vacancy.parsing.duration")
                .description("Продолжительность парсинга вакансий")
                .register(meterRegistry);

        this.parsingSuccess = Counter.builder("vacancy.parsing.success")
                .description("Количество успешных запусков парсинга")
                .register(meterRegistry);

        this.parsingErrors = Counter.builder("vacancy.parsing.errors")
                .description("Количество неудачных запусков парсинга")
                .register(meterRegistry);

        Gauge.builder("vacancy.database.records", databaseRecords, AtomicLong::get)
                .description("Текущее количество вакансий в базе данных")
                .register(meterRegistry);
    }

    @PostConstruct
    public void init() {
        databaseRecords.set(repository.count());

        Thread loggerThread = new Thread(() -> {
            while (true) {
                try {
                    String log = logQueue.take();
                    System.out.println("[LOG-DAEMON] " + log);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        });

        loggerThread.setDaemon(true);
        loggerThread.start();
    }

    public void fetchInitialData() {
        new Thread(() -> {
            logQueue.add("Запуск парсинга вакансий в отдельном потоке...");
            parseAndSaveVacancies("manual");
        }, "Initial-Parser-Thread").start();
    }

    @Scheduled(fixedRate = 60000)
    public void scheduledFetch() {
        logQueue.add("Плановая задача: запуск парсинга вакансий...");
        executorService.submit(() -> parseAndSaveVacancies("scheduled"));
    }

    private void parseAndSaveVacancies(String trigger) {
        Timer.Sample sample = Timer.start(meterRegistry);

        Span parsingSpan = tracer.nextSpan()
                .name("vacancy.parsing")
                .start();

        try (Tracer.SpanInScope scope = tracer.withSpan(parsingSpan)) {

            parsingSpan.tag("trigger", trigger);
            parsingSpan.tag("vacancies.count", "5");

            String[] titles = {
                    "Java Developer",
                    "Spring Boot Engineer",
                    "Backend Developer",
                    "Senior Java Developer",
                    "Middle Java Developer"
            };

            String[] companies = {"Yandex", "Sber", "Tinkoff", "VK", "Ozon"};

            String[] cities = {
                    "Москва",
                    "Санкт-Петербург",
                    "Новосибирск",
                    "Екатеринбург",
                    "Казань"
            };

            for (int i = 0; i < 5; i++) {
                try {
                    Thread.sleep(500);

                    Vacancy vacancy = generateVacancy(
                            titles, companies, cities
                    );

                    saveVacancy(vacancy);

                    databaseRecords.incrementAndGet();

                    logQueue.add(
                            "Сохранена вакансия: " + vacancy.getTitle()
                                    + " в " + vacancy.getCompany()
                                    + " (" + vacancy.getCity() + ")"
                    );

                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("Парсинг был прерван", e);
                }
            }

            parsingSuccess.increment();

        } catch (RuntimeException e) {
            parsingSpan.error(e);
            parsingErrors.increment();
            throw e;

        } finally {
            parsingSpan.end();
            sample.stop(parsingDuration);
        }
    }

    private Vacancy generateVacancy(
            String[] titles,
            String[] companies,
            String[] cities
    ) {
        Span span = tracer.nextSpan()
                .name("vacancy.generate")
                .start();

        try (Tracer.SpanInScope scope = tracer.withSpan(span)) {

            String title = titles[random.nextInt(titles.length)];
            String company = companies[random.nextInt(companies.length)];
            String city = cities[random.nextInt(cities.length)];
            double salary = 80000 + random.nextInt(150000);
            LocalDate date = LocalDate.now();

            return new Vacancy(title, company, salary, city, date);

        } catch (RuntimeException e) {
            span.error(e);
            throw e;

        } finally {
            span.end();
        }
    }

    private void saveVacancy(Vacancy vacancy) {
        Span span = tracer.nextSpan()
                .name("vacancy.database.save")
                .start();

        try (Tracer.SpanInScope scope = tracer.withSpan(span)) {

            repository.save(vacancy);

        } catch (RuntimeException e) {
            span.error(e);
            throw e;

        } finally {
            span.end();
        }
    }

    public List<Vacancy> getAllVacanciesParallel() {
        return repository.findBySalaryGreaterThanOrderByPublishedDateDesc(0.0);
    }

    @PreDestroy
    public void shutdown() {
        executorService.shutdown();
    }
}
