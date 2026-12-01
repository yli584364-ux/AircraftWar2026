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
        adapter = new ScoreAdapter(getLayoutInflater(), this::confirmDelete);
        ListView list = findViewById(R.id.scores);
        list.setItemsCanFocus(true);
        list.setAdapter(adapter);
        list.setEmptyView(status);
        findViewById(R.id.back_to_menu).setOnClickListener(view -> finish());

        Difficulty played = Difficulty.fromName(getIntent().getStringExtra(MainActivity.EXTRA_DIFFICULTY));
        modes.setSelection(state == null ? played.ordinal() : state.getInt("mode", played.ordinal()));
        modes.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                refresh();
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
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

    private void refresh() {
        int version = ++queryVersion;
        Difficulty difficulty = Difficulty.values()[modes.getSelectedItemPosition()];
        status.setText(R.string.loading_scores);
        adapter.replace(List.of());
        io.execute(() -> {
            try {
                List<ScoreRecord> rows = dao.getAllRecords(difficulty);
                runOnUiThread(() -> {
                    if (!isDestroyed() && version == queryVersion) {
                        status.setText(R.string.no_scores);
                        adapter.replace(rows);
                    }
                });
            } catch (RuntimeException error) {
                runOnUiThread(() -> {
                    if (!isDestroyed() && version == queryVersion) {
                        status.setText(R.string.database_error);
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
