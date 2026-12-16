package edu.hitsz.application;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.TextView;

import edu.hitsz.aircraftwar.R;

public final class LobbyActivity extends Activity {
    private EditText host;
    private EditText name;
    private EditText room;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_lobby);
        host = findViewById(R.id.host);
        name = findViewById(R.id.nickname);
        room = findViewById(R.id.join_code);
        host.setText(Network.host(this));
        name.setText(Network.settings(this).getString(Network.NAME, ""));
        Difficulty level = Difficulty.fromName(getIntent().getStringExtra(MainActivity.EXTRA_DIFFICULTY));
        TextView create = findViewById(R.id.create_room);
        create.setText(getString(R.string.create_room, level.displayName));
        create.setOnClickListener(view -> enter(""));
        findViewById(R.id.join_room).setOnClickListener(view -> {
            String code = room.getText().toString().trim();
            if (!code.matches("[0-9]{4}")) {
                room.setError(getString(R.string.code_hint));
                return;
            }
            enter(code);
        });
        findViewById(R.id.back_to_menu).setOnClickListener(view -> finish());
    }

    private void enter(String code) {
        String address = host.getText().toString().trim();
        String player = name.getText().toString().trim();
        if (address.isEmpty()) {
            host.setError(getString(R.string.server_hint));
            return;
        }
        if (player.isEmpty()) {
            name.setError(getString(R.string.player_name_required));
            return;
        }
        Network.settings(this).edit().putString(Network.HOST, address)
                .putString(Network.NAME, player).apply();
        Intent battle = new Intent(this, GameActivity.class);
        battle.putExtras(getIntent());
        battle.putExtra(Network.ROOM, code);
        startActivity(battle);
        finish();
    }
}
