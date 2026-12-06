package example.healthtech;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class AppointmentImageWorkflow {
    private static final String BASE_URL = "https://api.infrai.cc";
    private final String key;
    private final HttpClient http;

    public AppointmentImageWorkflow(String key) {
        if (key == null || key.isBlank()) throw new IllegalArgumentException("INFRAI_API_KEY is required");
        this.key = key;
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    }

    public String patientSafeStatus(String patientId, String channel, boolean resizeAccepted) {
        if (patientId == null || patientId.isBlank() || channel == null || channel.isBlank()) {
            return "HOLD_FOR_REVIEW";
        }
        return resizeAccepted ? "READY_FOR_REVIEW" : "HOLD_FOR_REVIEW";
    }

    public String resizeAppointmentImage(String image, int width, int height) throws IOException, InterruptedException {
        String body = "{\"image\":{\"image_id\":\"" + json(image) + "\"},\"width\":" + width
                + ",\"height\":" + height + ",\"fit\":\"contain\",\"enlarge\":false"
                + ",\"format\":\"jpeg\",\"store\":false}";
        return post("/v1/image/resize", body);
    }

    public String publishAppointment(String queue, String appointmentId, String operationId) throws IOException, InterruptedException {
        String payload = "{\"appointment_id\":\"" + json(appointmentId) + "\",\"operation_id\":\""
                + json(operationId) + "\"}";
        return post("/v1/queue/publish", "{\"queue\":\"" + json(queue) + "\",\"payload\":" + payload + "}");
    }

    public String consumeAppointment(String queue) throws IOException, InterruptedException {
        return post("/v1/queue/consume", "{\"queue\":\"" + json(queue) + "\",\"max_messages\":1,\"visibility_timeout\":30}");
    }

    private String post(String path, String body) throws IOException, InterruptedException {
        for (int attempt = 0; attempt < 3; attempt++) {
            HttpRequest request = HttpRequest.newBuilder(URI.create(BASE_URL + path))
                    .timeout(Duration.ofSeconds(30)).header("Authorization", "Bearer " + key)
                    .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            String envelope = response.body();
            boolean accepted = isOk(envelope);
            if (response.statusCode() == 429) {
                long wait = retryAfter(response);
                Thread.sleep(wait * (1L << attempt));
                continue;
            }
            if (!accepted) throw new IllegalStateException(error(envelope));
            return envelope;
        }
        throw new IOException("request retry budget exhausted");
    }

    private static boolean isOk(String envelope) { return envelope != null && Pattern.compile("\\\"ok\\\"\\s*:\\s*true").matcher(envelope).find(); }
    private static String error(String envelope) {
        Matcher m = Pattern.compile("\\\"message\\\"\\s*:\\s*\\\"([^\\\"]*)").matcher(envelope == null ? "" : envelope);
        return m.find() ? m.group(1) : "Infrai request rejected";
    }
    private static long retryAfter(HttpResponse<String> response) {
        try { return Math.max(1L, Long.parseLong(response.headers().firstValue("Retry-After").orElse("1"))); }
        catch (NumberFormatException e) { return 1L; }
    }
    private static String json(String value) { return value.replace("\\", "\\\\").replace("\"", "\\\""); }

    public static void main(String[] args) throws Exception {
        AppointmentImageWorkflow workflow = new AppointmentImageWorkflow(System.getenv("INFRAI_API_KEY"));
        if (args.length == 1 && args[0].equals("demo")) {
            String imageId = System.getenv("INFRAI_IMAGE_ID");
            if (imageId == null || imageId.isBlank()) {
                throw new IllegalArgumentException("INFRAI_IMAGE_ID is required for the demo");
            }
            String resized = workflow.resizeAppointmentImage(imageId, 1200, 900);
            System.out.println(resized);
            System.out.println(workflow.publishAppointment("appointment-images", "appt-001", "op-001"));
            System.out.println(workflow.patientSafeStatus("patient-001", "portal", true));
        } else {
            System.out.println("usage: AppointmentImageWorkflow demo");
        }
    }
}
