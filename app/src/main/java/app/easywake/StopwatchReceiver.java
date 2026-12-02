package app.easywake;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Android calls this when a countdown or focus phase comes due. */
public class StopwatchReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent in) {
        StopwatchAlerts.fire(c, in.getLongExtra("when", 0), in.getStringExtra("title"),
                in.getStringExtra("text"));
    }
}
