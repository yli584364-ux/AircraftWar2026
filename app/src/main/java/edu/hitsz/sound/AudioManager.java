package edu.hitsz.sound;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.SoundPool;
import android.util.Log;

import edu.hitsz.aircraftwar.R;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public final class AudioManager implements AutoCloseable {
    private static final String TAG = "AircraftWarAudio";
    private final Context context;
    private final SoundPool effects;
    private final Map<Integer, Integer> samples = new HashMap<>();
    private final Set<Integer> ready = new HashSet<>();
    private final int[] streams = new int[12];
    private int streamIndex;
    private MediaPlayer background;
    private int backgroundResource;
    private boolean prepared;
    private boolean playing;
    private boolean closed;

    public AudioManager(Context context) {
        this.context = context.getApplicationContext();
        AudioAttributes attributes = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build();
        effects = new SoundPool.Builder().setAudioAttributes(attributes).setMaxStreams(6).build();
        effects.setOnLoadCompleteListener((pool, id, status) -> {
            if (!closed && status == 0) {
                ready.add(id);
            }
        });
        for (int resource : new int[]{R.raw.bullet_hit, R.raw.get_supply,
                R.raw.bomb_explosion, R.raw.game_over}) {
            samples.put(resource, effects.load(this.context, resource, 1));
        }
    }

    public void playMusic(boolean boss) {
        int resource = boss ? R.raw.bgm_boss : R.raw.bgm;
        if (backgroundResource != resource || background == null) {
            stopMusic();
            try (var descriptor = context.getResources().openRawResourceFd(resource)) {
                MediaPlayer player = new MediaPlayer();
                background = player;
                backgroundResource = resource;
                player.setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build());
                player.setDataSource(descriptor.getFileDescriptor(),
                        descriptor.getStartOffset(), descriptor.getLength());
                player.setLooping(true);
                player.setVolume(0.55f, 0.55f);
                player.setOnPreparedListener(media -> {
                    if (media == background) {
                        prepared = true;
                        if (playing) {
                            media.start();
                        }
                    }
                });
                player.setOnErrorListener((media, what, extra) -> {
                    if (media == background) {
                        Log.w(TAG, "Music playback failed: " + what + "/" + extra);
                        stopMusic();
                    }
                    return true;
                });
                playing = true;
                player.prepareAsync();
            } catch (java.io.IOException | RuntimeException error) {
                Log.w(TAG, "Could not load background music", error);
                stopMusic();
            }
        } else {
            if (prepared && !playing) {
                background.start();
            }
            playing = true;
        }
    }

    public void playEffect(int resource) {
        Integer sample = samples.get(resource);
        if (!closed && ready.contains(sample)) {
            streams[streamIndex] = effects.play(sample, 0.7f, 0.7f, 1, 0, 1);
            streamIndex = (streamIndex + 1) % streams.length;
        }
    }

    public void pause() {
        boolean wasPlaying = playing;
        playing = false;
        if (background != null && prepared && wasPlaying) {
            background.pause();
        }
        for (int stream : streams) {
            if (stream != 0) {
                effects.stop(stream);
            }
        }
    }

    public void stopMusic() {
        if (background != null) {
            background.release();
            background = null;
        }
        backgroundResource = 0;
        prepared = false;
        playing = false;
    }

    @Override
    public void close() {
        closed = true;
        stopMusic();
        effects.release();
    }
}
