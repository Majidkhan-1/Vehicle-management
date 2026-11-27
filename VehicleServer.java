import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class VehicleServer {
    private static final Map<Integer, Vehicle> vehicles = new LinkedHashMap<Integer, Vehicle>();
    private static int nextId = 1;

    public static void main(String[] args) throws IOException {
        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "8080"));
        HttpServer server = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 0);
        server.createContext("/api/vehicles", VehicleServer::handleVehicles);
        server.createContext("/", VehicleServer::handleFrontend);
        server.start();
        System.out.println("Vehicle Management app is listening on port " + port);
    }

    private static void handleVehicles(HttpExchange exchange) throws IOException {
        try {
            String path = exchange.getRequestURI().getPath();
            String suffix = path.substring("/api/vehicles".length());
            if (!suffix.isEmpty() && !suffix.startsWith("/")) {
                sendError(exchange, 404, "Endpoint not found.");
                return;
            }

            if (suffix.isEmpty() && "GET".equals(exchange.getRequestMethod())) {
                synchronized (vehicles) {
                    sendJson(exchange, 200, vehiclesJson(new ArrayList<Vehicle>(vehicles.values())));
                }
                return;
            }

            if (suffix.isEmpty() && "POST".equals(exchange.getRequestMethod())) {
                VehicleData data = parseVehicleData(readRequestBody(exchange));
                synchronized (vehicles) {
                    if (findByRegistration(data.registration, 0) != null) {
                        sendError(exchange, 409, "A vehicle with that registration number already exists.");
                        return;
                    }
                    Vehicle vehicle = new Vehicle(nextId++, data);
                    vehicles.put(vehicle.id, vehicle);
                    sendJson(exchange, 201, vehicleJson(vehicle));
                }
                return;
            }

            if (suffix.isEmpty() || suffix.indexOf('/', 1) >= 0) {
                sendError(exchange, 404, "Endpoint not found.");
                return;
            }

            int id;
            try {
                id = Integer.parseInt(suffix.substring(1));
            } catch (NumberFormatException e) {
                sendError(exchange, 400, "Vehicle ID must be a whole number.");
                return;
            }

            synchronized (vehicles) {
                Vehicle existing = vehicles.get(id);
                if (existing == null) {
                    sendError(exchange, 404, "No vehicle found with ID " + id + ".");
                    return;
                }

                if ("GET".equals(exchange.getRequestMethod())) {
                    sendJson(exchange, 200, vehicleJson(existing));
                } else if ("PUT".equals(exchange.getRequestMethod())) {
                    VehicleData data = parseVehicleData(readRequestBody(exchange));
                    if (findByRegistration(data.registration, id) != null) {
                        sendError(exchange, 409, "Another vehicle already uses that registration number.");
                        return;
                    }
                    Vehicle updated = new Vehicle(id, data);
                    vehicles.put(id, updated);
                    sendJson(exchange, 200, vehicleJson(updated));
                } else if ("DELETE".equals(exchange.getRequestMethod())) {
                    vehicles.remove(id);
                    exchange.sendResponseHeaders(204, -1);
                } else {
                    exchange.getResponseHeaders().set("Allow", "GET, PUT, DELETE");
                    sendError(exchange, 405, "Method not allowed.");
                }
            }
        } catch (IllegalArgumentException e) {
            sendError(exchange, 400, e.getMessage());
        } finally {
            exchange.close();
        }
    }

    private static void handleFrontend(HttpExchange exchange) throws IOException {
        try {
            if (!"GET".equals(exchange.getRequestMethod())) {
                sendText(exchange, 405, "Method not allowed.", "text/plain; charset=utf-8");
                return;
            }

            Path dist = Paths.get("frontend", "dist").toAbsolutePath().normalize();
            Path index = dist.resolve("index.html");
            if (!Files.isRegularFile(index)) {
                sendText(exchange, 503,
                        "Frontend is not built yet. Run `cd frontend && npm install && npm run build`.",
                        "text/plain; charset=utf-8");
                return;
            }

            String requestPath = exchange.getRequestURI().getPath();
            Path requested = dist.resolve(requestPath.substring(1)).normalize();
            if (!requested.startsWith(dist) || !Files.isRegularFile(requested)) {
                requested = index;
            }

            String contentType = Files.probeContentType(requested);
            if (contentType == null) {
                contentType = "application/octet-stream";
            }
            sendBytes(exchange, 200, Files.readAllBytes(requested), contentType);
        } finally {
            exchange.close();
        }
    }

    private static String readRequestBody(HttpExchange exchange) throws IOException {
        byte[] body = exchange.getRequestBody().readNBytes(1_048_577);
        if (body.length > 1_048_576) {
            throw new IllegalArgumentException("Request body is too large.");
        }
        return new String(body, StandardCharsets.UTF_8);
    }

    private static VehicleData parseVehicleData(String json) {
        Map<String, Object> values = new JsonObjectParser(json).parse();
        String registration = requiredString(values, "registration");
        String make = requiredString(values, "make");
        String model = requiredString(values, "model");
        String color = requiredString(values, "color");
        String owner = requiredString(values, "owner");

        Object rawYear = values.get("year");
        if (!(rawYear instanceof Long)) {
            throw new IllegalArgumentException("Year must be a whole number.");
        }
        long year = (Long) rawYear;
        if (year < 1886 || year > 2100) {
            throw new IllegalArgumentException("Year must be between 1886 and 2100.");
        }
        return new VehicleData(registration, make, model, (int) year, color, owner);
    }

    private static String requiredString(Map<String, Object> values, String field) {
        Object value = values.get(field);
        if (!(value instanceof String) || ((String) value).trim().isEmpty()) {
            throw new IllegalArgumentException(field + " is required.");
        }
        return ((String) value).trim();
    }

    private static Vehicle findByRegistration(String registration, int exceptId) {
        for (Vehicle vehicle : vehicles.values()) {
            if (vehicle.id != exceptId && vehicle.registration.equalsIgnoreCase(registration)) {
                return vehicle;
            }
        }
        return null;
    }

    private static String vehiclesJson(List<Vehicle> items) {
        StringBuilder json = new StringBuilder("[");
        for (Vehicle vehicle : items) {
            if (json.length() > 1) {
                json.append(',');
            }
            json.append(vehicleJson(vehicle));
        }
        return json.append(']').toString();
    }

    private static String vehicleJson(Vehicle vehicle) {
        return "{\"id\":" + vehicle.id
                + ",\"registration\":" + quote(vehicle.registration)
                + ",\"make\":" + quote(vehicle.make)
                + ",\"model\":" + quote(vehicle.model)
                + ",\"year\":" + vehicle.year
                + ",\"color\":" + quote(vehicle.color)
                + ",\"owner\":" + quote(vehicle.owner) + "}";
    }

    private static String quote(String value) {
        StringBuilder json = new StringBuilder("\"");
        for (int i = 0; i < value.length(); i++) {
            char character = value.charAt(i);
            switch (character) {
                case '"':
                    json.append("\\\"");
                    break;
                case '\\':
                    json.append("\\\\");
                    break;
                case '\b':
                    json.append("\\b");
                    break;
                case '\f':
                    json.append("\\f");
                    break;
                case '\n':
                    json.append("\\n");
                    break;
                case '\r':
                    json.append("\\r");
                    break;
                case '\t':
                    json.append("\\t");
                    break;
                default:
                    if (character < 0x20) {
                        json.append(String.format("\\u%04x", (int) character));
                    } else {
                        json.append(character);
                    }
            }
        }
        return json.append('"').toString();
    }

    private static void sendError(HttpExchange exchange, int status, String message) throws IOException {
        sendJson(exchange, status, "{\"error\":" + quote(message) + "}");
    }

    private static void sendJson(HttpExchange exchange, int status, String body) throws IOException {
        sendText(exchange, status, body, "application/json; charset=utf-8");
    }

    private static void sendText(HttpExchange exchange, int status, String body, String contentType)
            throws IOException {
        sendBytes(exchange, status, body.getBytes(StandardCharsets.UTF_8), contentType);
    }

    private static void sendBytes(HttpExchange exchange, int status, byte[] body, String contentType)
            throws IOException {
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        exchange.sendResponseHeaders(status, body.length);
        exchange.getResponseBody().write(body);
    }

    private static final class VehicleData {
        private final String registration;
        private final String make;
        private final String model;
        private final int year;
        private final String color;
        private final String owner;

        private VehicleData(String registration, String make, String model, int year, String color, String owner) {
            this.registration = registration;
            this.make = make;
            this.model = model;
            this.year = year;
            this.color = color;
            this.owner = owner;
        }
    }

    private static final class Vehicle {
        private final int id;
        private final String registration;
        private final String make;
        private final String model;
        private final int year;
        private final String color;
        private final String owner;

        private Vehicle(int id, VehicleData data) {
            this.id = id;
            this.registration = data.registration;
            this.make = data.make;
            this.model = data.model;
            this.year = data.year;
            this.color = data.color;
            this.owner = data.owner;
        }
    }

    private static final class JsonObjectParser {
        private final String input;
        private int index;

        private JsonObjectParser(String input) {
            this.input = input;
        }

        private Map<String, Object> parse() {
            Map<String, Object> values = new LinkedHashMap<String, Object>();
            skipWhitespace();
            expect('{');
            skipWhitespace();
            if (take('}')) {
                finish();
                return values;
            }

            while (true) {
                skipWhitespace();
                String key = readString();
                skipWhitespace();
                expect(':');
                skipWhitespace();
                if (index >= input.length()) {
                    throw invalidJson();
                }
                Object value = input.charAt(index) == '"'
                        ? readString()
                        : readInteger();
                values.put(key, value);
                skipWhitespace();
                if (take('}')) {
                    finish();
                    return values;
                }
                expect(',');
            }
        }

        private String readString() {
            expect('"');
            StringBuilder value = new StringBuilder();
            while (index < input.length()) {
                char character = input.charAt(index++);
                if (character == '"') {
                    return value.toString();
                }
                if (character == '\\') {
                    if (index >= input.length()) {
                        throw invalidJson();
                    }
                    char escaped = input.charAt(index++);
                    switch (escaped) {
                        case '"':
                        case '\\':
                        case '/':
                            value.append(escaped);
                            break;
                        case 'b':
                            value.append('\b');
                            break;
                        case 'f':
                            value.append('\f');
                            break;
                        case 'n':
                            value.append('\n');
                            break;
                        case 'r':
                            value.append('\r');
                            break;
                        case 't':
                            value.append('\t');
                            break;
                        case 'u':
                            if (index + 4 > input.length()) {
                                throw invalidJson();
                            }
                            try {
                                value.append((char) Integer.parseInt(input.substring(index, index + 4), 16));
                            } catch (NumberFormatException e) {
                                throw invalidJson();
                            }
                            index += 4;
                            break;
                        default:
                            throw invalidJson();
                    }
                } else if (character < 0x20) {
                    throw invalidJson();
                } else {
                    value.append(character);
                }
            }
            throw invalidJson();
        }

        private Long readInteger() {
            int start = index;
            if (take('-') && index >= input.length()) {
                throw invalidJson();
            }
            while (index < input.length() && Character.isDigit(input.charAt(index))) {
                index++;
            }
            if (start == index || (input.charAt(start) == '-' && start + 1 == index)) {
                throw invalidJson();
            }
            try {
                return Long.parseLong(input.substring(start, index));
            } catch (NumberFormatException e) {
                throw invalidJson();
            }
        }

        private void skipWhitespace() {
            while (index < input.length() && Character.isWhitespace(input.charAt(index))) {
                index++;
            }
        }

        private void expect(char expected) {
            if (!take(expected)) {
                throw invalidJson();
            }
        }

        private boolean take(char expected) {
            if (index < input.length() && input.charAt(index) == expected) {
                index++;
                return true;
            }
            return false;
        }

        private void finish() {
            skipWhitespace();
            if (index != input.length()) {
                throw invalidJson();
            }
        }

        private IllegalArgumentException invalidJson() {
            return new IllegalArgumentException("Request body must be a valid JSON object.");
        }
    }
}
