package edu.hitsz.application;

import android.app.Activity;
import android.os.Bundle;
import android.widget.Toast;

public final class MainActivity extends Activity implements BaseGame.Listener {
    private BaseGame game;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        game = new BaseGame(this, Difficulty.NORMAL, this);
        setContentView(game);
    }

    @Override protected void onResume() {
        super.onResume();
        game.setActive(true);
    }
    @Override protected void onPause() {
        game.setActive(false);
        super.onPause();
    }
    @Override public void play(GameEngine.Effect effect) {}
    @Override public void gameOver(int score) {
        runOnUiThread(() -> Toast.makeText(this, "游戏结束 · " + score, Toast.LENGTH_LONG).show());
    }
}
