package edu.hitsz.application;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.TextView;

import edu.hitsz.aircraftwar.R;
import edu.hitsz.record.ScoreRecord;

import java.text.NumberFormat;
import java.util.List;
import java.util.function.Consumer;

final class ScoreAdapter extends BaseAdapter {
    private final LayoutInflater inflater;
    private final Consumer<ScoreRecord> delete;
    private final Consumer<ScoreRecord> upload;
    private final NumberFormat numbers = NumberFormat.getIntegerInstance();
    private List<ScoreRecord> records = List.of();

    ScoreAdapter(LayoutInflater inflater, Consumer<ScoreRecord> delete, Consumer<ScoreRecord> upload) {
        this.inflater = inflater;
        this.delete = delete;
        this.upload = upload;
    }

    void replace(List<ScoreRecord> records) {
        this.records = records;
        notifyDataSetChanged();
    }

    @Override public int getCount() { return records.size(); }
    @Override public ScoreRecord getItem(int position) { return records.get(position); }
    @Override public long getItemId(int position) { return getItem(position).getId(); }
    @Override public boolean hasStableIds() { return true; }

    @Override
    public View getView(int position, View recycled, ViewGroup parent) {
        View row = recycled;
        RowViews views;
        if (row == null) {
            row = inflater.inflate(R.layout.score_row, parent, false);
            views = new RowViews(row.findViewById(R.id.rank_number),
                    row.findViewById(R.id.player_name), row.findViewById(R.id.record_time),
                    row.findViewById(R.id.record_score), row.findViewById(R.id.delete_record),
                    row.findViewById(R.id.upload_record));
            row.setTag(views);
        } else {
            views = (RowViews) row.getTag();
        }
        ScoreRecord record = getItem(position);
        row.setBackgroundResource(position == 0 ? R.color.rank_highlight : R.color.panel);
        views.rank.setText(numbers.format(position + 1));
        views.name.setText(record.getPlayerName());
        views.time.setText(record.getFormattedTime());
        views.score.setText(numbers.format(record.getScore()));
        boolean local = !record.getUploadKey().isEmpty();
        views.delete.setVisibility(local ? View.VISIBLE : View.GONE);
        views.upload.setVisibility(local ? View.VISIBLE : View.GONE);
        boolean uploaded = record.getUploadedTo().equals(Network.host(parent.getContext()));
        views.upload.setText(uploaded ? R.string.sync_ok : R.string.upload);
        views.upload.setOnClickListener(view -> upload.accept(record));
        views.delete.setContentDescription(row.getResources().getString(R.string.delete_named,
                record.getPlayerName()));
        views.delete.setOnClickListener(view -> delete.accept(record));
        return row;
    }

    private record RowViews(TextView rank, TextView name, TextView time, TextView score,
                            Button delete, Button upload) {}
}
