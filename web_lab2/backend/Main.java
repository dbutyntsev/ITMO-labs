import com.fastcgi.FCGIInterface;
import java.math.BigDecimal;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class Main {
    // Состояние живёт между запросами, пока работает Java-процесс.
    private static final Map<String, List<String>> histories = new LinkedHashMap<>();
    private static final BigDecimal TWO = new BigDecimal("2");
    private static final List<BigDecimal> RADII = Arrays.asList(
            new BigDecimal("1"), new BigDecimal("1.5"), new BigDecimal("2"),
            new BigDecimal("2.5"), new BigDecimal("3"));

    public static void main(String[] args) {
        FCGIInterface fcgi = new FCGIInterface();
        while (fcgi.FCGIaccept() >= 0) {
            long start = System.nanoTime();
            try {
                handle(start);
            } catch (IllegalArgumentException e) {
                respond(400, "Bad Request", "{\"ok\":false,\"error\":" + quote(e.getMessage()) + "}", null, false);
            } catch (Exception e) {
                e.printStackTrace(System.err);
                respond(500, "Internal Server Error", "{\"ok\":false,\"error\":\"Internal server error\"}", null, false);
            }
        }
    }

    private static void handle(long start) {
        // Эта библиотека помещает параметры FastCGI в System properties.
        if (!"GET".equals(System.getProperty("REQUEST_METHOD"))) {
            respond(405, "Method Not Allowed", "{\"ok\":false,\"error\":\"Only GET is allowed\"}", null, true);
            return;
        }
        Map<String, String> p = parseQuery(System.getProperty("QUERY_STRING", ""));
        String action = p.getOrDefault("action", "check");
        String id = findSession(System.getProperty("HTTP_COOKIE", ""));
        boolean fresh = id == null;
        if (fresh) id = UUID.randomUUID().toString();
        List<String> history = histories.get(id);
        if (history == null) history = new ArrayList<>();
        switch (action) {
            case "check":
                requireKeys(p, "action", "x", "y", "r");
                BigDecimal x = number(p.get("x"), "X");
                BigDecimal y = number(p.get("y"), "Y");
                BigDecimal r = number(p.get("r"), "R");
                validate(x, y, r);
                boolean hit = isHit(x, y, r);
                long time = System.currentTimeMillis();
                long elapsed = System.nanoTime() - start;
                history.add("{\"x\":" + x.toPlainString() + ",\"y\":" + quote(p.get("y"))
                        + ",\"r\":" + r.toPlainString() + ",\"hit\":" + hit
                        + ",\"time\":" + time + ",\"elapsedNs\":" + elapsed + "}");
                break;
            case "history":
                requireKeys(p, "action");
                break;
            case "clear":
                requireKeys(p, "action");
                history.clear();
                break;
            default:
                throw new IllegalArgumentException("Unknown action");
        }
        histories.put(id, history);
        respond(200, "OK", "{\"ok\":true,\"results\":[" + String.join(",", history) + "]}", fresh ? id : null, false);
    }

    static Map<String, String> parseQuery(String query) {
        Map<String, String> result = new HashMap<>();
        if (query.length() > 2048) throw new IllegalArgumentException("Query too long");
        if (query.isEmpty()) return result;
        for (String part : query.split("&", -1)) {
            String[] pair = part.split("=", 2);
            if (pair.length != 2) throw new IllegalArgumentException("Invalid query parameter");
            String key = decode(pair[0]);
            String value = decode(pair[1]);
            if (result.putIfAbsent(key, value) != null) throw new IllegalArgumentException("Duplicate parameter");
        }
        return result;
    }

    private static String decode(String s) {
        return URLDecoder.decode(s, StandardCharsets.UTF_8);
    }

    private static void requireKeys(Map<String, String> p, String... allowed) {
        if (!Arrays.asList(allowed).containsAll(p.keySet())) throw new IllegalArgumentException("Unexpected parameter");
    }

    static BigDecimal number(String s, String field) {
        if (s == null || s.length() > 128 || !s.matches("[+-]?\\d+(\\.\\d+)?")) {
            throw new IllegalArgumentException(field + ": invalid number");
        }
        return new BigDecimal(s);
    }

    static void validate(BigDecimal x, BigDecimal y, BigDecimal r) {
        if (x.stripTrailingZeros().scale() > 0 || x.compareTo(new BigDecimal("-3")) < 0 || x.compareTo(new BigDecimal("5")) > 0)
            throw new IllegalArgumentException("X must be an integer from -3 to 5");
        if (y.compareTo(new BigDecimal("-3")) <= 0 || y.compareTo(new BigDecimal("5")) >= 0)
            throw new IllegalArgumentException("Y must be in (-3, 5)");
        if (RADII.stream().noneMatch(v -> v.compareTo(r) == 0))
            throw new IllegalArgumentException("R must be 1, 1.5, 2, 2.5 or 3");
    }

    static boolean isHit(BigDecimal x, BigDecimal y, BigDecimal r) {
        boolean circle = x.signum() >= 0 && y.signum() >= 0
                && x.multiply(x).add(y.multiply(y)).compareTo(r.multiply(r)) <= 0;
        boolean triangle = x.signum() <= 0 && y.signum() >= 0
                && y.multiply(TWO).compareTo(x.add(r)) <= 0;
        boolean rectangle = x.signum() >= 0 && y.signum() <= 0
                && x.multiply(TWO).compareTo(r) <= 0 && y.compareTo(r.negate()) >= 0;
        return circle || triangle || rectangle;
    }

    private static String findSession(String cookie) {
        for (String part : cookie.split(";")) {
            String[] pair = part.trim().split("=", 2);
            if (pair.length == 2 && pair[0].equals("lab2session") && histories.containsKey(pair[1])) return pair[1];
        }
        return null;
    }

    private static String quote(String s) {
        StringBuilder out = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            if (c == '"' || c == '\\') out.append('\\').append(c);
            else if (c < 32) out.append(String.format("\\u%04x", (int)c));
            else out.append(c);
        }
        return out.append('"').toString();
    }

    private static void respond(int status, String reason, String body, String cookie, boolean allowGet) {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        // CGI-заголовки: Apache сам формирует HTTP-ответ (без -nph).
        String headers = "Status: " + status + " " + reason + "\r\n"
                + "Content-Type: application/json; charset=UTF-8\r\n"
                + "Content-Length: " + bytes.length + "\r\n"
                + "Cache-Control: no-store\r\n"
                + "X-Content-Type-Options: nosniff\r\n"
                + (allowGet ? "Allow: GET\r\n" : "")
                + (cookie == null ? "" : "Set-Cookie: lab2session=" + cookie + "; Path=/; HttpOnly; SameSite=Strict\r\n")
                + "\r\n";
        System.out.print(headers);
        System.out.write(bytes, 0, bytes.length);
        System.out.flush();
    }
}
