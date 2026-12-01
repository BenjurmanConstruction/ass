package app.easywake;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Android calls this when a Week ahead heads-up comes due. */
public class WeekReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent in) {
        WeekAlerts.fire(c, in.getLongExtra("when", 0), in.getIntExtra("kind", 0),
                in.getLongExtra("release", 0));
    }
}
