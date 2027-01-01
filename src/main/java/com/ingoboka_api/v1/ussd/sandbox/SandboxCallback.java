package com.ingoboka_api.v1.ussd.sandbox;

import com.ingoboka_api.v1.ussd.menu.UssdMessages;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.concurrent.Executors;

/** Standalone demo. Replay cumulative menu digits, without customer data or storage. */
public final class SandboxCallback {
    private static final String PATH = "/api/v1/ussd/callback";
    static final String CODE = "*384*36408#";

    private SandboxCallback() {}

    public static void main(String[] args) throws IOException {
        var server = HttpServer.create(new InetSocketAddress(8080), 32);
        server.setExecutor(Executors.newFixedThreadPool(4));
        server.createContext("/", SandboxCallback::handle);
        server.start();
    }

    private static void handle(HttpExchange ex) throws IOException {
        try (ex) {
            var path = ex.getRequestURI().getPath();
            if ("/health".equals(path) && "GET".equals(ex.getRequestMethod())) {
                reply(ex, 200, "UP");
                return;
            }
            if (!PATH.equals(path) || !"POST".equals(ex.getRequestMethod())) {
                reply(ex, 404, "END Unknown route");
                return;
            }
            var bytes = ex.getRequestBody().readNBytes(4097);
            if (bytes.length > 4096) {
                reply(ex, 413, "END Request too long");
                return;
            }
            reply(ex, 200, callback(new String(bytes, StandardCharsets.UTF_8)));
        }
    }

    private static void reply(HttpExchange ex, int status, String message) throws IOException {
        byte[] data = message.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        ex.sendResponseHeaders(status, data.length);
        ex.getResponseBody().write(data);
    }

    static String callback(String form) {
        var fields = new HashMap<String, String>();
        try {
            for (String pair : form.split("&")) {
                int sep = pair.indexOf('=');
                if (sep < 1) continue;
                var key = URLDecoder.decode(pair.substring(0, sep), StandardCharsets.UTF_8);
                var value = URLDecoder.decode(pair.substring(sep + 1), StandardCharsets.UTF_8);
                if (fields.putIfAbsent(key, value) != null) return "END Invalid request";
            }
        } catch (IllegalArgumentException badEncoding) {
            return "END Invalid request";
        }
        if (!CODE.equals(fields.get("serviceCode"))) return "END Unknown service code";
        if (fields.getOrDefault("sessionId", "").isBlank() || fields.getOrDefault("phoneNumber", "").isBlank()) {
            return "END Invalid session";
        }
        return menu(fields.getOrDefault("text", ""));
    }

    private enum Step { HOME, LANGUAGE, PRODUCTS, PAYMENT, REGISTER, INVALID }

    static String menu(String text) {
        if (text.length() > 128) return "END Restart / Ongera utangire";
        var step = Step.HOME;
        String lang = "rw";
        if (!text.isEmpty()) {
            for (String digit : text.split("\\*", -1)) {
                boolean en = lang.equals("en");
                if ("0".equals(digit)) {
                    step = Step.HOME;
                    continue;
                }
                if ("9".equals(digit)) return en ? "END Demo cancelled" : "END Igerageza ryahagaritswe";
                switch (step) {
                    case HOME -> {
                        if ("2".equals(digit)) return en
                                ? "END DEMO PA-001: Personal Accident Micro. Simulated active policy. No real cover."
                                : "END DEMO PA-001: Ubwishingizi bw'impanuka. Ni urugero gusa, nta bwishingizi bwatanzwe.";
                        if ("5".equals(digit)) return UssdMessages.help(lang);
                        step = switch (digit) {
                            case "1" -> Step.PRODUCTS;
                            case "3" -> Step.PAYMENT;
                            case "4" -> Step.REGISTER;
                            case "6" -> Step.LANGUAGE;
                            default -> Step.INVALID;
                        };
                    }
                    case LANGUAGE -> {
                        if ("1".equals(digit) || "2".equals(digit)) {
                            lang = "2".equals(digit) ? "en" : "rw";
                            step = Step.HOME;
                        } else step = Step.INVALID;
                    }
                    case PRODUCTS -> {
                        if ("1".equals(digit)) step = Step.PAYMENT;
                        else step = Step.INVALID;
                    }
                    case PAYMENT -> {
                        if ("1".equals(digit)) return en
                                ? "END DEMO: Payment simulated. No money moved. No insurance issued."
                                : "END DEMO: Ni igerageza gusa. Nta mafaranga yishyuwe. Nta bwishingizi bwatanzwe.";
                        step = Step.INVALID;
                    }
                    case REGISTER -> {
                        if ("1".equals(digit)) return en
                                ? "END DEMO: Sample registration complete. No account created."
                                : "END DEMO: Kwiyandikisha byageragejwe. Nta konti yafunguwe.";
                        step = Step.INVALID;
                    }
                    case INVALID -> step = Step.INVALID;
                }
            }
        }
        boolean en = lang.equals("en");
        return switch (step) {
            case HOME -> "CON Ingoboka DEMO\n" + UssdMessages.mainMenu(lang).substring(4);
            case LANGUAGE -> UssdMessages.languageMenu();
            case PRODUCTS -> en
                    ? "CON DEMO: Personal Accident Micro\n500 RWF/month. No real cover.\n1. Try payment\n0. Back"
                    : "CON DEMO: Ubwishingizi bw'impanuka\n500 RWF ku kwezi. Ni urugero gusa.\n1. Gerageza kwishyura\n0. Subira";
            case PAYMENT -> en
                    ? "CON DEMO: Simulate 500 RWF? No money moves. Never enter a PIN.\n1. Confirm\n9. Cancel\n0. Back"
                    : "CON DEMO: Gerageza kwishyura 500 RWF? Nta mafaranga akurwa kuri konti. Ntushyiremo PIN.\n1. Emeza\n9. Hagarika\n0. Subira";
            case REGISTER -> en
                    ? "CON DEMO: Try registration with a fictional profile? No account will be created.\n1. Confirm\n9. Cancel\n0. Back"
                    : "CON DEMO: Gerageza kwiyandikisha ukoresheje urugero gusa? Nta konti ifungurwa.\n1. Emeza\n9. Hagarika\n0. Subira";
            case INVALID -> UssdMessages.invalidOption(lang);
        };
    }
}
