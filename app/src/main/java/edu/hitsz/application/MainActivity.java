package edu.hitsz.application;

import android.app.Activity;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.widget.ImageView;
import edu.hitsz.aircraftwar.R;

public final class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_preview);
        ImageView background = findViewById(R.id.preview_background);
        ImageView hero = findViewById(R.id.preview_hero);
        background.setImageBitmap(BitmapFactory.decodeResource(getResources(), R.drawable.bg));
        hero.setImageBitmap(BitmapFactory.decodeResource(getResources(), R.drawable.hero));
    }
}
