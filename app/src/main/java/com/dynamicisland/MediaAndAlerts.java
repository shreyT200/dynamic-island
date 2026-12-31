package com.dynamicisland;

import android.app.Notification;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.ArrayList;
import java.util.List;

/** Tells the island what is playing and what just arrived. Unbound by the system while the island is off. */
public class MediaAndAlerts extends NotificationListenerService {

    static MediaAndAlerts instance;

    private final List<Player> players = new ArrayList<>();
    private final MediaSessionManager.OnActiveSessionsChangedListener sessionsChanged = this::watch;
    private MediaSessionManager sessions; // null while not watching
    private String lastAlert;

    private class Player extends MediaController.Callback {
        final MediaController controller;
        private boolean wasPlaying;

        Player(MediaController controller) {
            this.controller = controller;
            wasPlaying = isPlaying(controller);
            controller.registerCallback(this);
        }

        @Override
        public void onPlaybackStateChanged(PlaybackState state) {
            // Players also report every seek and position change; only play/pause matters here.
            boolean now = state != null && state.isActive();
            if (now == wasPlaying) return;
            wasPlaying = now;
            mediaChanged();
        }

        @Override
        public void onMetadataChanged(MediaMetadata metadata) {
            mediaChanged();
        }
    }

    @Override
    public void onListenerConnected() {
        instance = this;
        if (IslandService.instance != null && IslandService.isOn(this)) begin();
        else requestUnbind();
    }

    @Override
    public void onListenerDisconnected() {
        end();
        if (instance == this) instance = null;
    }

    @Override
    public void onDestroy() {
        onListenerDisconnected();
        super.onDestroy();
    }

    /** The system may connect this before or after the island starts, so both sides call it. */
    void begin() {
        if (sessions != null) return;
        ComponentName me = new ComponentName(this, MediaAndAlerts.class);
        sessions = getSystemService(MediaSessionManager.class);
        sessions.addOnActiveSessionsChangedListener(sessionsChanged, me);
        watch(sessions.getActiveSessions(me));
    }

    void end() {
        if (sessions == null) return;
        sessions.removeOnActiveSessionsChangedListener(sessionsChanged);
        sessions = null;
        watch(null);
    }

    private void watch(List<MediaController> active) {
        for (Player p : players) p.controller.unregisterCallback(p);
        players.clear();
        if (active != null) for (MediaController c : active) players.add(new Player(c));
        mediaChanged();
    }

    private void mediaChanged() {
        if (IslandService.instance != null) IslandService.instance.onMediaChanged();
    }

    /** The session that is playing right now, or null. */
    MediaController playing() {
        for (Player p : players) if (isPlaying(p.controller)) return p.controller;
        return null;
    }

    static boolean isPlaying(MediaController c) {
        PlaybackState state = c.getPlaybackState();
        return state != null && state.isActive();
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn, RankingMap rankings) {
        IslandService island = IslandService.instance;
        Notification n = sbn.getNotification();
        Ranking ranking = new Ranking();
        if (island == null || !rankings.getRanking(sbn.getKey(), ranking)) return;
        // An app updating a notification it asked to announce only once.
        if ((n.flags & Notification.FLAG_ONLY_ALERT_ONCE) != 0 && sbn.getKey().equals(lastAlert)) return;
        if (ranking.matchesInterruptionFilter()
                && worthShowing(ranking.getImportance(), n.flags, n.category, n.fullScreenIntent != null)) {
            lastAlert = sbn.getKey();
            island.onAlert(sbn);
        }
    }

    /** Calls and alarms stay with the system banner: the island would cover its answer and stop buttons. */
    static boolean worthShowing(int importance, int flags, String category, boolean fullScreen) {
        int skip = Notification.FLAG_ONGOING_EVENT | Notification.FLAG_GROUP_SUMMARY;
        return importance >= NotificationManager.IMPORTANCE_DEFAULT
                && (flags & skip) == 0
                && !fullScreen
                && !Notification.CATEGORY_CALL.equals(category)
                && !Notification.CATEGORY_ALARM.equals(category)
                && !Notification.CATEGORY_TRANSPORT.equals(category);
    }
}
