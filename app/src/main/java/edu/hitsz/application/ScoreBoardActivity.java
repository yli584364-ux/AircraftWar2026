package edu.hitsz.application;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.text.InputFilter;
import android.view.View;
import android.widget.AdapterView;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import edu.hitsz.aircraftwar.R;
import edu.hitsz.dao.RecordDao;
import edu.hitsz.dao.SQLiteRecordDao;
import edu.hitsz.record.ScoreRecord;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 排行榜页面，负责选择榜单、提交操作请求并展示结果。
 * 本机数据交给 RecordDao，网络请求交给 CloudScores，列表行由 ScoreAdapter 绑定。
 */
public final class ScoreBoardActivity extends Activity {
    static final String EXTRA_SCORE = "score";
    // 数据库和网络操作按提交顺序执行。某次网络请求较慢时，后续任务会排队等待。
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private RecordDao dao;
    private ScoreAdapter adapter;
    private Spinner modes;
    private Spinner source;
    private TextView status;
    private boolean drawSaveDialog;
    private boolean saving;
    private EditText nameField;
    // 主线程每次发起查询都递增版本号，用来识别用户切换筛选条件前发出的旧请求。
    private int queryVersion;

    /**
     * 创建排行榜页面，连接列表、数据源和行内操作，恢复难度与可能尚未提交的昵称。
     * 从游戏结算进入时可以保存新成绩；从菜单直接进入时只查看已有记录。
     */
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_scores);
        dao = new SQLiteRecordDao(this);
        status = findViewById(R.id.score_status);
        modes = findViewById(R.id.difficulty);
        source = findViewById(R.id.source);
        // 把确认删除和上传的方法传给适配器。行按钮只需把对应的 ScoreRecord 传回页面。
        adapter = new ScoreAdapter(getLayoutInflater(), this::confirmDelete, this::confirmUpload);
        ListView list = findViewById(R.id.scores);
        list.setItemsCanFocus(true);
        list.setAdapter(adapter);
        // 列表为空时由同一个文本控件提示加载中、暂无成绩或读取失败。
        list.setEmptyView(status);
        findViewById(R.id.back_to_menu).setOnClickListener(view -> finish());

        Difficulty played = Difficulty.fromName(getIntent().getStringExtra(MainActivity.EXTRA_DIFFICULTY));
        modes.setSelection(state == null ? played.ordinal() : state.getInt("mode", played.ordinal()));
        findViewById(R.id.server).setOnClickListener(view -> editServer());
        findViewById(R.id.reload).setOnClickListener(view -> refresh());
        findViewById(R.id.summary).setOnClickListener(view -> showStatistics());
        AdapterView.OnItemSelectedListener selection = new AdapterView.OnItemSelectedListener() {
            /** 选择难度或榜单来源后，按两项控件的最新组合重新查询。 */
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                refresh();
            }
            /** 没有选中项时保留现有显示，等控件产生有效选择后再查询。 */
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        };
        modes.setOnItemSelectedListener(selection);
        source.setOnItemSelectedListener(selection);
        // 真实得分可以是 0，因此用 -1 区分“从主菜单进入”和“本局得了零分”。
        int score = getIntent().getIntExtra(EXTRA_SCORE, -1);
        drawSaveDialog = state == null ? score >= 0 : state.getBoolean("drawSaveDialog");
        if (drawSaveDialog) {
            showSaveDialog(played, score, state == null ? "" : state.getString("draft", ""));
        }
    }

    /**
     * 在系统重建页面前保存难度、昵称草稿和弹窗状态。
     * 保存请求已提交时跳过弹窗恢复，减少用户重复提交同一局成绩的机会。
     */
    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean("drawSaveDialog", drawSaveDialog && !saving);
        state.putInt("mode", modes.getSelectedItemPosition());
        if (nameField != null) {
            state.putString("draft", nameField.getText().toString());
        }
    }

    /**
     * 展示单机结算后的昵称输入框。先校验昵称，再将成绩写入本机数据库。
     * @param difficulty 刚结束那一局的难度，决定记录归属的榜单。
     * @param score 本局最终得分，允许为 0。
     * @param draft 页面重建前的输入内容，首次显示时为空串。
     */
    private void showSaveDialog(Difficulty difficulty, int score, String draft) {
        nameField = new EditText(this);
        nameField.setSingleLine();
        nameField.setHint(R.string.player_name_hint);
        nameField.setText(draft);
        nameField.setFilters(new InputFilter[]{new InputFilter.LengthFilter(24)});
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(getString(R.string.save_score_title, score))
                .setView(nameField)
                .setNegativeButton(R.string.skip_score, (box, which) -> drawSaveDialog = false)
                .setPositiveButton(R.string.save_score, null)
                .create();
        dialog.setOnCancelListener(box -> drawSaveDialog = false);
        dialog.show();
        // 弹窗显示后接管保存按钮。验证失败时可在原输入框提示，保留玩家已填的内容。
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            String player = nameField.getText().toString().trim();
            if (player.isEmpty()) {
                nameField.setError(getString(R.string.player_name_required));
                return;
            }
            // 异步写库期间锁住两个按钮并禁止取消，避免连续点击插入多条相同成绩。
            saving = true;
            dialog.setCancelable(false);
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(false);
            io.execute(() -> {
                try {
                    // 新记录的数据库主键由 SQLite 分配，ScoreRecord 在构造时生成可重用的上传标识。
                    dao.addRecord(difficulty, new ScoreRecord(0, player, score, Instant.now()));
                    // 后台任务只负责写入。对话框和列表由主线程操作，页面已销毁时丢弃回调。
                    runOnUiThread(() -> {
                        if (isDestroyed()) {
                            return;
                        }
                        drawSaveDialog = false;
                        saving = false;
                        dialog.dismiss();
                        refresh();
                    });
                } catch (RuntimeException error) {
                    runOnUiThread(() -> {
                        if (isDestroyed()) {
                            return;
                        }
                        // 写入失败后恢复按钮，玩家可以修改内容、重试或选择跳过。
                        saving = false;
                        dialog.setCancelable(true);
                        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(true);
                        nameField.setError(getString(R.string.database_error));
                    });
                }
            });
        });
    }

    /**
     * 弹窗确认后删除选中的本机成绩，再重新查询以更新名次。
     * 使用数据库主键定位，避免同名玩家或列表排序变化造成误删。已上传的记录仍留在服务器。
     */
    private void confirmDelete(ScoreRecord record) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.delete_record)
                .setMessage(getString(R.string.delete_confirm, record.getPlayerName()))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.delete_record, (dialog, which) -> io.execute(() -> {
                    try {
                        dao.deleteRecord(record.getId());
                        runOnUiThread(() -> {
                            if (!isDestroyed()) {
                                refresh();
                            }
                        });
                    } catch (RuntimeException error) {
                        runOnUiThread(() -> {
                            if (!isDestroyed()) {
                                new AlertDialog.Builder(this).setMessage(R.string.database_error)
                                        .setPositiveButton(android.R.string.ok, null).show();
                            }
                        });
                    }
                })).show();
    }

    /**
     * 按每档难度从本机已保存的成绩计算局数、最高分和平均分，用一个对话框展示。
     * 无成绩时显示空状态，避免把统计对象的初始极值误当成真实最高分。
     */
    private void showStatistics() {
        io.execute(() -> {
            try {
                java.util.ArrayList<String> lines = new java.util.ArrayList<>();
                for (Difficulty level : Difficulty.values()) {
                    java.util.IntSummaryStatistics summary = dao.getAllRecords(level).stream()
                            .mapToInt(ScoreRecord::getScore).summaryStatistics();
                    lines.add(summary.getCount() == 0 ? getString(R.string.stats_empty, level.displayName)
                            : getString(R.string.stats_line, level.displayName, summary.getCount(),
                                    summary.getMax(), summary.getAverage()));
                }
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    new AlertDialog.Builder(this).setTitle(R.string.local_stats)
                            .setMessage(String.join("\n\n", lines))
                            .setPositiveButton(android.R.string.ok, null).show();
                });
            } catch (RuntimeException error) {
                runOnUiThread(() -> Toast.makeText(this, R.string.database_error, Toast.LENGTH_SHORT).show());
            }
        });
    }

    /**
     * 让玩家修改联机和榜单共用的服务器地址。保存非空值后刷新当前榜单。
     * 刷新时行内的上传状态也会根据目标服务器重新判断。
     */
    private void editServer() {
        EditText address = new EditText(this);
        address.setSingleLine();
        address.setText(Network.host(this));
        new AlertDialog.Builder(this).setTitle(R.string.server_hint).setView(address)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    String host = address.getText().toString().trim();
                    if (!host.isEmpty()) {
                        Network.settings(this).edit().putString(Network.HOST, host).apply();
                        refresh();
                    }
                }).show();
    }

    /**
     * 询问玩家是否上传指定的本机记录，确认后在后台发送并处理结果。
     * @param row 用户点击上传按钮时对应的成绩，重试时继续使用它的上传键。
     */
    private void confirmUpload(ScoreRecord row) {
        // 先取得当前难度与服务器地址，确保弹窗中确认的目标和后台实际请求的目标一致。
        Difficulty level = Difficulty.values()[modes.getSelectedItemPosition()];
        String host = Network.host(this);
        new AlertDialog.Builder(this)
                .setMessage(getString(R.string.upload_prompt, row.getPlayerName(), row.getScore(), host))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.upload, (dialog, which) -> io.execute(() -> {
                    try {
                        CloudScores.upload(host, level, row);
                        // 只有收到 OK 才标记目标服务器。若本机标记失败，重试仍可通过原 UUID 去重。
                        dao.markUploaded(row.getUploadKey(), host);
                        runOnUiThread(() -> {
                            if (!isDestroyed()) refresh();
                        });
                    } catch (java.io.IOException | RuntimeException error) {
                        runOnUiThread(() -> {
                            if (!isDestroyed()) Toast.makeText(this, R.string.offline, Toast.LENGTH_LONG).show();
                        });
                    }
                })).show();
    }

    /**
     * 读取当前筛选条件，发起一次异步查询，并在主线程更新列表或错误提示。
     * 来源下标 0、1、2 分别对应本机、在线单机和在线对战，与资源数组 sources 的顺序一致。
     */
    private void refresh() {
        int version = ++queryVersion;
        int board = source.getSelectedItemPosition();
        findViewById(R.id.summary).setVisibility(board == 0 ? View.VISIBLE : View.GONE);
        String host = Network.host(this);
        findViewById(R.id.score_actions).setVisibility(board == 0 ? View.VISIBLE : View.GONE);
        Difficulty difficulty = Difficulty.values()[modes.getSelectedItemPosition()];
        // 清空旧列表让空视图显示加载提示，避免把上一档的成绩误看成当前查询结果。
        status.setText(R.string.loading_scores);
        adapter.replace(List.of());
        io.execute(() -> {
            try {
                List<ScoreRecord> rows = board == 0 ? dao.getAllRecords(difficulty)
                        : CloudScores.read(host, difficulty, board == 2);
                runOnUiThread(() -> {
                    // 例如玩家从简单切到困难，先前的简单榜请求即使成功也不能再覆盖困难榜。
                    if (!isDestroyed() && version == queryVersion) {
                        status.setText(R.string.no_scores);
                        adapter.replace(rows);
                    }
                });
            } catch (java.io.IOException | RuntimeException error) {
                runOnUiThread(() -> {
                    // 旧请求的错误提示也要过滤，避免新榜单已经加载时仍显示上一次的网络错误。
                    if (!isDestroyed() && version == queryVersion) {
                        status.setText(board == 0 ? R.string.database_error : R.string.offline);
                    }
                });
            }
        });
    }

    /**
     * 将关闭数据库的动作排到已提交任务之后，再停止接收新任务。
     * 已排队的操作仍可执行完毕，避免正在读写时提前关闭数据库。
     */
    @Override
    protected void onDestroy() {
        io.execute(dao::close);
        io.shutdown();
        super.onDestroy();
    }
}
