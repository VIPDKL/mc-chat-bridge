package com.mc.chatbridge;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.widget.TextView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;

@RunWith(RobolectricTestRunner.class)
@org.robolectric.annotation.Config(sdk = 34)
public class MainActivityTest {

    @Test
    public void activityInflatesAndShowsDefaults() {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        assertNotNull(activity.findViewById(R.id.btnStart));
        assertNotNull(activity.findViewById(R.id.btnStop));
        assertNotNull(activity.findViewById(R.id.btnAdmin));
        assertNotNull(activity.findViewById(R.id.tvPreview));

        TextView port = activity.findViewById(R.id.tvPort);
        assertTrue(port.getText().toString().length() > 0);

        TextView preview = activity.findViewById(R.id.tvPreview);
        assertTrue(preview.getText().toString().contains("暂无数据")
                || preview.getText().toString().length() > 0);
    }
}
