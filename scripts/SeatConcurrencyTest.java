import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class SeatConcurrencyTest {

    static final String THEATRE = "http://localhost:8083";
    static final String BOOKING = "http://localhost:8082";
    // A movie that exists (validated by ShowService). This is the one from your latest show:
    static final String MOVIE_ID = "2c5da736-eb62-4558-81f9-d5c672654187";

    // Racers per seat (arg 0 overrides). 3 is gentle on 8GB; bump to 5+ to stress harder.
    static int CONTENDERS_PER_SEAT = 3;

    static final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10)).build();

    public static void main(String[] args) throws Exception {
        if (args.length > 0) CONTENDERS_PER_SEAT = Integer.parseInt(args[0]);

        // 1) Fresh theatre
        String theatreId = extractId(post(THEATRE + "/api/v1/theatres",
                "{\"name\":\"Race Test Multiplex " + System.currentTimeMillis()
                        + "\",\"city\":\"Bengaluru\",\"address\":\"MG Road\"}"));
        System.out.println("theatreId = " + theatreId);

        // 2) Fresh screen
        String screenId = extractId(post(THEATRE + "/api/v1/screens",
                "{\"name\":\"Audi Race\",\"totalSeats\":100,\"theatreId\":\"" + theatreId + "\"}"));
        System.out.println("screenId  = " + screenId);

        // 3) 100 seats A1..J10 (A-E STANDARD, F-G PREMIUM, H-J VIP)
        StringBuilder body = new StringBuilder("[");
        for (int r = 0; r < 10; r++) {
            char row = (char) ('A' + r);
            String type = r < 5 ? "STANDARD" : (r < 7 ? "PREMIUM" : "VIP");
            for (int n = 1; n <= 10; n++) {
                if (body.length() > 1) body.append(',');
                body.append("{\"rowLabel\":\"").append(row).append("\",\"seatNumber\":")
                        .append(n).append(",\"seatType\":\"").append(type).append("\"}");
            }
        }
        body.append(']');
        String seatsResp = post(THEATRE + "/api/v1/screens/" + screenId + "/seats", body.toString());

        // Parse seat id + label from the response
        List<String> seatIds = new ArrayList<>();
        List<String> seatLabels = new ArrayList<>();
        Matcher obj = Pattern.compile("\\{[^{}]*\\}").matcher(seatsResp);
        while (obj.find()) {
            String o = obj.group();
            seatIds.add(strField(o, "id"));
            seatLabels.add(strField(o, "rowLabel") + numField(o, "seatNumber"));
        }
        int N = seatIds.size();
        System.out.println("seats created = " + N);

        // 4) Fresh show (createShow initializes ALL these seats to AVAILABLE in Redis)
        String showBody = "{\"movieId\":\"" + MOVIE_ID + "\",\"screenId\":\"" + screenId + "\","
                + "\"startTime\":\"2026-07-24T18:00:00\",\"endTime\":\"2026-07-24T21:00:00\","
                + "\"language\":\"English\",\"basePrice\":250}";
        String showId = extractId(post(THEATRE + "/api/v1/shows", showBody));
        System.out.println("showId    = " + showId);

        // 5) Race
        int total = N * CONTENDERS_PER_SEAT;
        System.out.printf("%nFiring %d concurrent bookings: %d seats x %d contenders each%n",
                total, N, CONTENDERS_PER_SEAT);

        ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor();
        CyclicBarrier barrier = new CyclicBarrier(total);
        AtomicInteger[] winCount = new AtomicInteger[N];
        AtomicReferenceArray<String> winningBooking = new AtomicReferenceArray<>(N);
        for (int i = 0; i < N; i++) winCount[i] = new AtomicInteger();
        AtomicInteger created = new AtomicInteger(), rejected = new AtomicInteger(), unexpected = new AtomicInteger();

        List<Future<?>> futures = new ArrayList<>();
        for (int s = 0; s < N; s++) {
            final int idx = s;
            for (int c = 0; c < CONTENDERS_PER_SEAT; c++) {
                futures.add(pool.submit(() -> {
                    String req = "{\"userId\":\"" + UUID.randomUUID() + "\",\"showId\":\"" + showId
                            + "\",\"totalAmount\":250,\"seatIds\":[\"" + seatIds.get(idx) + "\"]}";
                    try {
                        barrier.await(60, TimeUnit.SECONDS);
                        HttpResponse<String> r = http.send(
                                HttpRequest.newBuilder(URI.create(BOOKING + "/bookings"))
                                        .timeout(Duration.ofSeconds(20))
                                        .header("Content-Type", "application/json")
                                        .POST(HttpRequest.BodyPublishers.ofString(req)).build(),
                                HttpResponse.BodyHandlers.ofString());
                        int sc = r.statusCode();
                        if (sc == 201) {
                            created.incrementAndGet();
                            winCount[idx].incrementAndGet();
                            winningBooking.set(idx, tryExtractId(r.body()));
                        } else if (sc == 500 || sc == 409 || sc == 400) {
                            rejected.incrementAndGet();
                        } else {
                            unexpected.incrementAndGet();
                        }
                    } catch (Exception e) {
                        unexpected.incrementAndGet();
                    }
                    return null;
                }));
            }
        }
        for (Future<?> f : futures) f.get();
        pool.shutdown();

        // 6) Report
        List<String> oversold = new ArrayList<>();
        List<String> won = new ArrayList<>();
        for (int i = 0; i < N; i++) {
            int w = winCount[i].get();
            if (w > 1) oversold.add(seatLabels.get(i) + " (won " + w + " times!)");
            if (w >= 1) won.add(seatLabels.get(i) + " -> booking " + winningBooking.get(i));
        }

        System.out.println("\n== RESULTS ==");
        System.out.println("total requests : " + total);
        System.out.println("201 CREATED    : " + created.get());
        System.out.println("rejected       : " + rejected.get());
        System.out.println("unexpected     : " + unexpected.get());
        System.out.println("distinct seats won: " + won.size() + " / " + N);

        System.out.println("\n-- WINNING SEATS --");
        won.sort(Comparator.naturalOrder());
        won.forEach(System.out::println);

        if (oversold.isEmpty()) {
            System.out.println("\n✅ PASS: every seat won by at most ONE booking. Double-spend prevented.");
            if (unexpected.get() > 0)
                System.out.println("   (note: " + unexpected.get()
                        + " transport errors — lower CONTENDERS_PER_SEAT if you want a perfectly clean run.)");
        } else {
            System.out.println("\n❌ FAIL: OVERSOLD seats -> " + oversold);
        }
    }

    static String post(String url, String json) throws Exception {
        HttpResponse<String> r = http.send(
                HttpRequest.newBuilder(URI.create(url))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(json)).build(),
                HttpResponse.BodyHandlers.ofString());
        if (r.statusCode() / 100 != 2)
            throw new RuntimeException("POST " + url + " -> " + r.statusCode() + " : " + r.body());
        return r.body();
    }

    static String extractId(String body) {
        String id = tryExtractId(body);
        if (id == null) throw new RuntimeException("no id in: " + body);
        return id;
    }
    static String tryExtractId(String body) {
        Matcher m = Pattern.compile("\"id\"\\s*:\\s*\"([0-9a-fA-F\\-]{36})\"").matcher(body);
        return m.find() ? m.group(1) : null;
    }
    static String strField(String o, String name) {
        Matcher m = Pattern.compile("\"" + name + "\"\\s*:\\s*\"([^\"]+)\"").matcher(o);
        return m.find() ? m.group(1) : "";
    }
    static String numField(String o, String name) {
        Matcher m = Pattern.compile("\"" + name + "\"\\s*:\\s*(\\d+)").matcher(o);
        return m.find() ? m.group(1) : "";
    }
}