package com.chintamani.tictactoe;

// Same fields as the server's GameState (filled in from JSON by Gson)
public class Game {
    int id;
    int user1Id;
    String user1Name;
    int user2Id;
    String user2Name;
    String status;
    Integer winnerId;     // null while playing, or for a draw
    Integer turnUserId;
    String[] board;       // nine squares: "", "x" or "o"
}
