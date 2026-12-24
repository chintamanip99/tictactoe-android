package com.chintamani.tictactoe;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;

// One helper for every call to the backend. Call it from a background thread.
public class Api {
    static final String SERVER = "https://13-222-37-235.sslip.io";
    private static final String NO_SERVER = "Could not reach the server. Is the backend running?";

    static class ApiException extends Exception {
        final int status;
        ApiException(String message, int status) { super(message); this.status = status; }
    }

    static String call(String method, String path, String token, Object body) throws ApiException {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(SERVER + "/api/" + path).openConnection();
            c.setRequestMethod(method);
            c.setConnectTimeout(15000);
            c.setReadTimeout(15000);
            if (token != null) c.setRequestProperty("Authorization", "Bearer " + token);
            if (body != null) {
                c.setRequestProperty("Content-Type", "application/json");
                c.setDoOutput(true);
                try (OutputStream out = c.getOutputStream()) {
                    out.write(new Gson().toJson(body).getBytes(StandardCharsets.UTF_8));
                }
            }
            int status = c.getResponseCode();
            boolean ok = status >= 200 && status < 300;
            String text = read(ok ? c.getInputStream() : c.getErrorStream());
            if (!ok) throw new ApiException(errorFrom(text), status);
            return text;
        } catch (IOException e) {
            throw new ApiException(NO_SERVER, 0);
        }
    }

    private static String read(InputStream in) {
        if (in == null) return "";
        try (Scanner s = new Scanner(in, "UTF-8").useDelimiter("\\A")) {
            return s.hasNext() ? s.next() : "";
        }
    }

    private static String errorFrom(String text) {
        try {
            return new Gson().fromJson(text, JsonObject.class).get("error").getAsString();
        } catch (RuntimeException e) {
            return NO_SERVER;
        }
    }
}
