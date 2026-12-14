package app.easywake;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Android calls this when the morning Market Theory brief comes due. */
public class TheoryReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent in) {
        TheoryBrief.fire(c);
    }
}
