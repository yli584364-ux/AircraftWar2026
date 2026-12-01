package edu.hitsz.application;

import android.app.Activity;
import android.os.Bundle;
import edu.hitsz.aircraftwar.R;

public final class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_preview);
    }
}
