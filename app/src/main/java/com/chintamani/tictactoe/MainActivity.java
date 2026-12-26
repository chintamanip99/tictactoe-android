package com.chintamani.tictactoe;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.google.gson.Gson;
import com.microsoft.signalr.HubConnection;
import com.microsoft.signalr.HubConnectionBuilder;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import io.reactivex.rxjava3.core.Single;

public class MainActivity extends Activity {
    private static final int PAPER = 0xFFFBFDFF, INK = 0xFF1D2A4D, BLUE = 0xFF2453C9, RED = 0xFFC93636;
    private static final int X_COLOR = 0xFFFF0000, O_COLOR = 0xFF0000FF; // bright red and blue
    private static final int WRAP = LinearLayout.LayoutParams.WRAP_CONTENT;
    private static final int FILL = LinearLayout.LayoutParams.MATCH_PARENT;

    private final Gson gson = new Gson();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService background = Executors.newCachedThreadPool();
    // Newest game first
    private final Map<Integer, Game> games = new TreeMap<>(Collections.reverseOrder());

    private Typeface kalam;
    private SharedPreferences prefs;
    private LinearLayout main;       // the current screen
    private LinearLayout content;    // selected game and game list
    private TextView error;
    private User user;
    private HubConnection hub;
    private Integer selectedId;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        try {
            kalam = Typeface.createFromAsset(getAssets(), "kalam_bold.ttf");
        } catch (RuntimeException e) {
            kalam = Typeface.create("casual", Typeface.BOLD); // used until the font file is added
        }
        prefs = getSharedPreferences("session", MODE_PRIVATE);
        user = gson.fromJson(prefs.getString("user", null), User.class);

        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setFitsSystemWindows(true);
        scroll.setBackgroundColor(PAPER);

        LinearLayout page = column();
        page.setGravity(Gravity.CENTER_HORIZONTAL);
        page.setBackground(new PaperDrawable(getResources().getDisplayMetrics().density));

        main = column();
        main.setPadding(dp(16), dp(24), dp(16), dp(24));
        int width = Math.min(getResources().getDisplayMetrics().widthPixels, dp(416));
        page.addView(main, new LinearLayout.LayoutParams(width, WRAP));
        scroll.addView(page, new ScrollView.LayoutParams(FILL, WRAP));
        setContentView(scroll);

        show();
    }

    @Override protected void onDestroy() {
        stopHub();
        super.onDestroy();
    }

    // Catch up on anything missed while the app was in the background
    @Override protected void onResume() {
        super.onResume();
        if (user != null) load();
    }

    // ---------- screens ----------

    private void show() {
        main.removeAllViews();
        TextView title = heading("Tic Tac Toe", 32);
        main.addView(title, block(21, 21));
        if (user == null) showLogin();
        else showLobby();
    }

    private void showLogin() {
        main.addView(text("Username"));
        EditText username = input("", false);
        main.addView(username, sized(FILL, dp(44), 0, 12));
        main.addView(text("Password"));
        EditText password = input("", true);
        main.addView(password, sized(FILL, dp(44), 0, 12));

        LinearLayout row = row();
        row.addView(button("Log in", false, () -> signIn("login", username, password)));
        LinearLayout.LayoutParams gap = sized(WRAP, WRAP, 0, 0);
        gap.leftMargin = dp(8);
        row.addView(button("Create account", true, () -> signIn("register", username, password)), gap);
        main.addView(row);

        error = errorView();
        main.addView(error, block(16, 16));
    }

    private void showLobby() {
        LinearLayout top = row();
        SpannableStringBuilder playing = new SpannableStringBuilder("Playing as ");
        append(playing, user.username, new StyleSpan(Typeface.BOLD));
        top.addView(text(playing), new LinearLayout.LayoutParams(0, WRAP, 1));
        top.addView(button("Log out", true, this::logout));
        main.addView(top, block(8, 8));

        // Play against the computer: the game starts at once and you move first
        main.addView(button("Play computer", false, () -> act("games/computer", null, null)), block(8, 12));

        // Two players: challenge another user by name
        main.addView(text("Or challenge a player"), block(0, 4));
        LinearLayout form = row();
        EditText opponent = input("Opponent’s username", false);
        form.addView(opponent, new LinearLayout.LayoutParams(0, dp(44), 1));
        LinearLayout.LayoutParams gap = sized(WRAP, WRAP, 0, 0);
        gap.leftMargin = dp(8);
        form.addView(button("Challenge", false, () -> {
            Map<String, Object> body = new HashMap<>();
            body.put("opponent", opponent.getText().toString());
            act("games", body, () -> opponent.setText(""));
        }), gap);
        main.addView(form);

        error = errorView();
        main.addView(error, block(16, 16));

        content = column();
        main.addView(content);
        renderGames();
        connect();
    }

    private void renderGames() {
        if (user == null || content == null) return;
        content.removeAllViews();

        Game selected = selectedId == null ? null : games.get(selectedId);
        if (selected != null) renderGame(selected);

        content.addView(heading("Your games", 24), block(20, 12));
        if (games.isEmpty()) content.addView(text("No games yet. Play the computer or challenge someone above."));

        for (Game g : games.values()) {
            LinearLayout item = row();
            item.setPadding(dp(16), dp(8), dp(16), dp(8));
            item.setBackground(box(PAPER, g.id == (selectedId == null ? -1 : selectedId) ? BLUE : INK));
            String other = g.user1Id == user.userId ? g.user2Name : g.user1Name;
            item.addView(text("Game " + g.id + " with " + other), new LinearLayout.LayoutParams(0, WRAP, 1));
            item.addView(text(g.status.replace("_", " ")));
            item.setOnClickListener(v -> { selectedId = g.id; renderGames(); });
            content.addView(item, block(0, 6));
        }
    }

    private void renderGame(Game game) {
        boolean isUser2 = user.userId == game.user2Id; // only user2 can accept and start
        boolean myTurn = game.turnUserId != null && game.turnUserId == user.userId;

        SpannableStringBuilder who = new SpannableStringBuilder(game.user2Name + " is ");
        append(who, "x", new ForegroundColorSpan(X_COLOR));
        who.append(", ").append(game.user1Name).append(" is ");
        append(who, "o", new ForegroundColorSpan(O_COLOR));
        content.addView(text(who), block(8, 8));

        TextView message = text(message(game, isUser2, myTurn));
        message.setTypeface(Typeface.DEFAULT_BOLD);
        content.addView(message, block(8, 8));

        if (isUser2 && game.status.equals("pending"))
            content.addView(button("Accept", false, () -> act("games/" + game.id + "/accept", null, null)), sized(WRAP, WRAP, 0, 0));
        if (isUser2 && game.status.equals("accepted"))
            content.addView(button("Start game", false, () -> act("games/" + game.id + "/start", null, null)), sized(WRAP, WRAP, 0, 0));

        // The ink background shows through the 3dp gaps as the grid lines
        LinearLayout board = column();
        board.setBackgroundColor(INK);
        for (int r = 0; r < 3; r++) {
            LinearLayout line = new LinearLayout(this);
            line.setBaselineAligned(false);
            for (int c = 0; c < 3; c++) {
                int position = r * 3 + c;
                String mark = game.board[position];
                SquareCell cell = new SquareCell(this);
                cell.setText(mark);
                cell.setTextSize(64);
                cell.setTypeface(kalam);
                cell.setIncludeFontPadding(false);
                cell.setGravity(Gravity.CENTER);
                cell.setTextColor(mark.equals("x") ? X_COLOR : O_COLOR);
                cell.setBackgroundColor(PAPER);
                cell.setContentDescription("Square " + (position + 1) + ": " + (mark.isEmpty() ? "empty" : mark));
                if (myTurn && mark.isEmpty()) {
                    cell.setOnClickListener(v -> {
                        Map<String, Object> body = new HashMap<>();
                        body.put("position", position);
                        act("games/" + game.id + "/moves", body, null);
                    });
                }
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, WRAP, 1);
                if (c > 0) p.leftMargin = dp(3);
                line.addView(cell, p);
            }
            board.addView(line, block(r > 0 ? 3 : 0, 0));
        }
        content.addView(board, block(16, 0));
    }

    private String message(Game game, boolean isUser2, boolean myTurn) {
        switch (game.status) {
            case "pending": return isUser2 ? "You have been challenged." : "Waiting for " + game.user2Name + " to accept.";
            case "accepted": return isUser2 ? "Ready when you are." : "Waiting for " + game.user2Name + " to start.";
            case "in_progress": return myTurn ? "Your turn." : "Waiting for the other player.";
            default:
                if (game.winnerId == null) return "It’s a draw.";
                return game.winnerId == user.userId ? "You won!" : "You lost.";
        }
    }

    // ---------- server ----------

    private void signIn(String path, EditText username, EditText password) {
        error.setText("");
        Map<String, Object> body = new HashMap<>();
        body.put("username", username.getText().toString());
        body.put("password", password.getText().toString());
        background.execute(() -> {
            try {
                String json = Api.call("POST", path, null, body);
                ui.post(() -> {
                    if (user != null) return; // double tap
                    user = gson.fromJson(json, User.class);
                    prefs.edit().putString("user", json).apply();
                    show();
                });
            } catch (Api.ApiException e) {
                ui.post(() -> { if (user == null) error.setText(e.getMessage()); });
            }
        });
    }

    private void logout() {
        stopHub();
        prefs.edit().clear().apply();
        user = null;
        content = null;
        selectedId = null;
        games.clear();
        show();
    }

    private void fail(Api.ApiException e) {
        if (e.status == 401) logout();
        else error.setText(e.getMessage());
    }

    private void load() {
        User me = user;
        background.execute(() -> {
            try {
                Game[] list = gson.fromJson(Api.call("GET", "games", me.token, null), Game[].class);
                ui.post(() -> {
                    if (user != me) return; // logged out meanwhile
                    for (Game g : list) games.put(g.id, g);
                    renderGames();
                });
            } catch (Api.ApiException e) {
                ui.post(() -> { if (user == me) fail(e); });
            }
        });
    }

    // Run an action; the server replies with the updated game
    private void act(String path, Object body, Runnable onDone) {
        User me = user;
        error.setText("");
        background.execute(() -> {
            try {
                Game game = gson.fromJson(Api.call("POST", path, me.token, body), Game.class);
                ui.post(() -> {
                    if (user != me) return;
                    games.put(game.id, game);
                    selectedId = game.id;
                    if (onDone != null) onDone.run();
                    renderGames();
                });
            } catch (Api.ApiException e) {
                ui.post(() -> { if (user == me) fail(e); });
            }
        });
    }

    // Live updates over SignalR
    private void connect() {
        User me = user;
        hub = HubConnectionBuilder.create(Api.SERVER + "/hub")
                .withAccessTokenProvider(Single.just(me.token))
                .build();
        HubConnection current = hub;
        current.on("gameUpdated", game -> ui.post(() -> {
            if (user != me) return;
            games.put(game.id, game);
            renderGames();
        }), Game.class);
        current.onClosed(e -> retry(current));
        load(); // show games even if the websocket is slow or broken
        start(current);
    }

    private void start(HubConnection connection) {
        connection.start().subscribe(
                () -> ui.post(() -> { if (hub == connection) load(); }),
                e -> retry(connection));
    }

    // The Java client does not reconnect by itself
    private void retry(HubConnection connection) {
        ui.postDelayed(() -> {
            if (hub == connection) start(connection);
        }, 3000);
    }

    private void stopHub() {
        if (hub == null) return;
        HubConnection old = hub;
        hub = null;
        old.stop().subscribe(() -> { }, e -> { });
    }

    // ---------- small view helpers ----------

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private LinearLayout column() {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        return v;
    }

    private LinearLayout row() {
        LinearLayout v = new LinearLayout(this);
        v.setGravity(Gravity.CENTER_VERTICAL);
        v.setBaselineAligned(false);
        return v;
    }

    private LinearLayout.LayoutParams sized(int width, int height, int top, int bottom) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(width, height);
        p.topMargin = dp(top);
        p.bottomMargin = dp(bottom);
        return p;
    }

    private LinearLayout.LayoutParams block(int top, int bottom) {
        return sized(FILL, WRAP, top, bottom);
    }

    private TextView text(CharSequence value) {
        TextView v = new TextView(this);
        v.setText(value);
        v.setTextSize(16);
        v.setTextColor(INK);
        return v;
    }

    private TextView heading(String value, int size) {
        TextView v = text(value);
        v.setTextSize(size);
        v.setTypeface(kalam);
        return v;
    }

    private TextView errorView() {
        TextView v = text("");
        v.setTextColor(RED);
        v.setMinHeight(dp(24));
        return v;
    }

    private GradientDrawable box(int fill, int border) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setStroke(dp(2), border);
        d.setCornerRadius(dp(4));
        return d;
    }

    private TextView button(String label, boolean plain, Runnable action) {
        TextView v = text(label);
        v.setTextColor(plain ? INK : 0xFFFFFFFF);
        v.setBackground(box(plain ? PAPER : INK, INK));
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(18), dp(11), dp(18), dp(11));
        v.setOnClickListener(x -> action.run());
        return v;
    }

    private EditText input(String hint, boolean secret) {
        EditText v = new EditText(this);
        v.setHint(hint);
        v.setTextSize(16);
        v.setTextColor(INK);
        v.setSingleLine(true);
        v.setInputType(InputType.TYPE_CLASS_TEXT | (secret
                ? InputType.TYPE_TEXT_VARIATION_PASSWORD
                : InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS));
        v.setPadding(dp(10), 0, dp(10), 0);
        v.setBackground(box(0xFFFFFFFF, INK));
        v.setOnFocusChangeListener((x, focused) -> v.setBackground(box(0xFFFFFFFF, focused ? BLUE : INK)));
        return v;
    }

    private void append(SpannableStringBuilder s, String part, Object span) {
        int start = s.length();
        s.append(part);
        s.setSpan(span, start, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }
}
