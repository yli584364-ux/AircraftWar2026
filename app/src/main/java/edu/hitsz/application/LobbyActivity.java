package edu.hitsz.application;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.TextView;

import edu.hitsz.aircraftwar.R;

/** 联机入口。收集服务器、昵称和房间号，随后把同一组游戏设置交给 GameActivity。 */
public final class LobbyActivity extends Activity {
    private EditText host;
    private EditText name;
    private EditText room;

    /**
     * 初始化联机表单，回填上次使用的服务器和昵称，并显示本次建房采用的难度。
     * 创建按钮和加入按钮分别准备参数，最终都调用 enter 完成页面跳转。
     */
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
        // 约定空房间号代表创建请求；实际房间号由服务器分配，以避免两位房主选中相同号码。
        create.setOnClickListener(view -> enter(""));
        findViewById(R.id.join_room).setOnClickListener(view -> {
            String code = room.getText().toString().trim();
            // 表单只检查四位数字格式。房间是否存在、是否还有空位由服务端在加入时判断。
            if (!code.matches("[0-9]{4}")) {
                room.setError(getString(R.string.code_hint));
                return;
            }
            enter(code);
        });
        findViewById(R.id.back_to_menu).setOnClickListener(view -> finish());
    }

    /**
     * 检查地址和昵称，保存联机偏好并打开游戏页。
     * @param code 建房时传空串，加入时传已通过格式检查的四位房间号。
     */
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
        // 先沿用主菜单传入的难度和声音开关，再加入 ROOM 参数。即使值为空串，也代表联机。
        battle.putExtras(getIntent());
        battle.putExtra(Network.ROOM, code);
        startActivity(battle);
        // 结束大厅页，使玩家退出对局后直接回到主菜单。
        finish();
    }
}
