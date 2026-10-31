package kr.toeic6w;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Boot, timer, "complete" and re-post events all end in a notification refresh. */
public class Rx extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        Context c = context.getApplicationContext();
        String a = intent.getAction();
        if (Notifier.ACT_CHECK.equals(a)) {
            String k = intent.getStringExtra("k");
            String id = intent.getStringExtra("id");
            if (k != null && id != null) Store.markDone(c, k, id);
        }
        Notifier.refresh(c);
        if (Remote.due(c)) {
            final PendingResult pr = goAsync();
            Remote.sync(c, false, null, new Runnable() {
                @Override
                public void run() {
                    pr.finish();
                }
            });
        }
    }
}
