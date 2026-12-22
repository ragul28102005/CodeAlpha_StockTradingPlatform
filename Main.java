import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

public class Main {
    static class Stock {
        double price;
        int owned;
        Stock(double price) { this.price = price; }
    }
    static Map<String, Stock> market = new LinkedHashMap<>();
    static List<String> history = new ArrayList<>();
    static double cash = 100000;

    static void action(Map<String, String> f) {
        String type = f.getOrDefault("type", "");
        if (type.equals("tick")) {
            for (Stock s : market.values()) s.price = Math.round(s.price * (0.95 + Math.random() * 0.10) * 100) / 100.0;
            history.add("Prices updated. Portfolio value: " + String.format("%.2f", total()));
            return;
        }
        Stock s = market.get(f.get("symbol"));
        int q = Integer.parseInt(f.getOrDefault("qty", ""));
        if (s == null || q <= 0) throw new IllegalArgumentException("Quantity must be positive.");
        if (type.equals("buy")) {
            if (q * s.price > cash) throw new IllegalArgumentException("Not enough cash.");
            cash -= q * s.price;
            s.owned += q;
        } else {
            if (q > s.owned) throw new IllegalArgumentException("Not enough shares.");
            cash += q * s.price;
            s.owned -= q;
        }
        history.add(String.format("%s %d %s at %.2f. Portfolio value: %.2f", type, q, f.get("symbol"), s.price, total()));
    }

    static double total() {
        return cash + market.values().stream().mapToDouble(s -> s.price * s.owned).sum();
    }

    static String page() {
        String h = String.format("<p>Cash: %.2f | Portfolio value: %.2f</p><table><tr><th>Stock<th>Price<th>Owned<th>Trade</tr>", cash, total());
        for (var e : market.entrySet())
            h += String.format("<tr><td>%s<td>%.2f<td>%d<td><form method=post><input type=hidden name=symbol value=%s>"
                + "<input name=qty type=number min=1 value=1 required><button name=type value=buy>Buy</button><button name=type value=sell>Sell</button></form>",
                e.getKey(), e.getValue().price, e.getValue().owned, e.getKey());
        h += "</table><form method=post><button name=type value=tick>Update market prices</button></form><h2>History</h2>";
        for (int i = history.size() - 1; i >= 0; i--) h += "<p>" + esc(history.get(i));
        return h;
    }

    static void save() throws IOException {
        List<String> out = new ArrayList<>();
        out.add("" + cash);
        for (var e : market.entrySet()) out.add(e.getKey() + "," + e.getValue().price + "," + e.getValue().owned);
        out.addAll(history);
        Files.write(Path.of("portfolio.txt"), out);
    }

    static void load() throws IOException {
        market.put("TCS", new Stock(3500));
        market.put("INFY", new Stock(1500));
        market.put("WIPRO", new Stock(500));
        List<String> in = read("portfolio.txt");
        if (in.isEmpty()) return;
        cash = Double.parseDouble(in.get(0));
        for (int i = 1; i <= market.size(); i++) {
            String[] p = in.get(i).split(",");
            Stock s = market.get(p[0]);
            s.price = Double.parseDouble(p[1]);
            s.owned = Integer.parseInt(p[2]);
        }
        history.addAll(in.subList(market.size() + 1, in.size()));
    }

    static String message = "";

    public static void main(String[] args) throws IOException {
        load();
        HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 8080), 0);
        server.createContext("/", Main::handle);
        server.start();
        System.out.println("Open http://localhost:8080");
    }

    static void handle(HttpExchange x) throws IOException {
        if (x.getRequestMethod().equals("POST")) {
            String raw = new String(x.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            Map<String, String> f = new HashMap<>();
            for (String pair : raw.split("&")) {
                String[] p = pair.split("=", 2);
                if (p.length == 2) f.put(p[0], URLDecoder.decode(p[1], StandardCharsets.UTF_8).trim());
            }
            try { action(f); save(); }
            catch (IllegalArgumentException | java.time.DateTimeException e) { message = "Please check your input. " + e.getMessage(); }
            x.getResponseHeaders().set("Location", "/");
            x.sendResponseHeaders(303, -1);
        } else {
            String html = "<!doctype html><meta charset=utf-8><meta name=viewport content='width=device-width'><title>Stock Trading Platform</title>"
                + "<style>body{font-family:system-ui;max-width:720px;margin:auto;padding:16px;background:#f3f6f8;color:#17232d}"
                + "h1{border-bottom:4px solid #1f4e99}table{width:100%;border-collapse:collapse;background:white}td,th{padding:8px;border:1px solid #ccd;text-align:left}"
                + "input,select,button{padding:8px;margin:4px}button{background:#1f4e99;color:white;border:0}</style>"
                + "<h1>Stock Trading Platform</h1><p><b>" + esc(message) + "</b></p>" + page();
            message = "";
            byte[] b = html.getBytes(StandardCharsets.UTF_8);
            x.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
            x.sendResponseHeaders(200, b.length);
            x.getResponseBody().write(b);
        }
        x.close();
    }

    static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    static List<String> read(String file) throws IOException {
        Path p = Path.of(file);
        return Files.exists(p) ? Files.readAllLines(p) : List.of();
    }
}
