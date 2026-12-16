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

public final class ScoreBoardActivity extends Activity {
    static final String EXTRA_SCORE = "score";
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private RecordDao dao;
    private ScoreAdapter adapter;
    private Spinner modes;
    private Spinner source;
    private TextView status;
    private boolean drawSaveDialog;
    private boolean saving;
    private EditText nameField;
    private int queryVersion;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_scores);
        dao = new SQLiteRecordDao(this);
        status = findViewById(R.id.score_status);
        modes = findViewById(R.id.difficulty);
        source = findViewById(R.id.source);
        adapter = new ScoreAdapter(getLayoutInflater(), this::confirmDelete, this::confirmUpload);
        ListView list = findViewById(R.id.scores);
        list.setItemsCanFocus(true);
        list.setAdapter(adapter);
        list.setEmptyView(status);
        findViewById(R.id.back_to_menu).setOnClickListener(view -> finish());

        Difficulty played = Difficulty.fromName(getIntent().getStringExtra(MainActivity.EXTRA_DIFFICULTY));
        modes.setSelection(state == null ? played.ordinal() : state.getInt("mode", played.ordinal()));
        findViewById(R.id.server).setOnClickListener(view -> editServer());
        findViewById(R.id.reload).setOnClickListener(view -> refresh());
        findViewById(R.id.summary).setOnClickListener(view -> showStatistics());
        AdapterView.OnItemSelectedListener selection = new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                refresh();
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        };
        modes.setOnItemSelectedListener(selection);
        source.setOnItemSelectedListener(selection);
        int score = getIntent().getIntExtra(EXTRA_SCORE, -1);
        drawSaveDialog = state == null ? score >= 0 : state.getBoolean("drawSaveDialog");
        if (drawSaveDialog) {
            showSaveDialog(played, score, state == null ? "" : state.getString("draft", ""));
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean("drawSaveDialog", drawSaveDialog && !saving);
        state.putInt("mode", modes.getSelectedItemPosition());
        if (nameField != null) {
            state.putString("draft", nameField.getText().toString());
        }
    }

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
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            String player = nameField.getText().toString().trim();
            if (player.isEmpty()) {
                nameField.setError(getString(R.string.player_name_required));
                return;
            }
            saving = true;
            dialog.setCancelable(false);
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(false);
            io.execute(() -> {
                try {
                    dao.addRecord(difficulty, new ScoreRecord(0, player, score, Instant.now()));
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

    private void confirmUpload(ScoreRecord row) {
        Difficulty level = Difficulty.values()[modes.getSelectedItemPosition()];
        String host = Network.host(this);
        new AlertDialog.Builder(this)
                .setMessage(getString(R.string.upload_prompt, row.getPlayerName(), row.getScore(), host))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.upload, (dialog, which) -> io.execute(() -> {
                    try {
                        CloudScores.upload(host, level, row);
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

    private void refresh() {
        int version = ++queryVersion;
        int board = source.getSelectedItemPosition();
        findViewById(R.id.summary).setVisibility(board == 0 ? View.VISIBLE : View.GONE);
        String host = Network.host(this);
        findViewById(R.id.score_actions).setVisibility(board == 0 ? View.VISIBLE : View.GONE);
        Difficulty difficulty = Difficulty.values()[modes.getSelectedItemPosition()];
        status.setText(R.string.loading_scores);
        adapter.replace(List.of());
        io.execute(() -> {
            try {
                List<ScoreRecord> rows = board == 0 ? dao.getAllRecords(difficulty)
                        : CloudScores.read(host, difficulty, board == 2);
                runOnUiThread(() -> {
                    if (!isDestroyed() && version == queryVersion) {
                        status.setText(R.string.no_scores);
                        adapter.replace(rows);
                    }
                });
            } catch (java.io.IOException | RuntimeException error) {
                runOnUiThread(() -> {
                    if (!isDestroyed() && version == queryVersion) {
                        status.setText(board == 0 ? R.string.database_error : R.string.offline);
                    }
                });
            }
        });
    }

    @Override
    protected void onDestroy() {
        io.execute(dao::close);
        io.shutdown();
        super.onDestroy();
    }
}
