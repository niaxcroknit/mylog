package com.nia.mylog;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.widget.RemoteViews;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 홈 화면 위젯: 오늘 할 일과 일정을 보여 주고, 할 일을 누르면 완료(×)로 체크해요. */
public class TodayWidget extends AppWidgetProvider {
    static final String ACTION_TOGGLE = "com.nia.mylog.widget.TOGGLE";
    /** 앱을 열면서 바로 "오늘에 기록" 창을 띄워요. (위젯의 + 버튼, 앱 아이콘 바로가기) */
    public static final String ACTION_QUICK_ADD = "com.nia.mylog.QUICK_ADD";
    static final String EXTRA_DATE = "date";
    static final String EXTRA_ID = "id";

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        for (int id : ids) manager.updateAppWidget(id, build(context, id));
        manager.notifyAppWidgetViewDataChanged(ids, R.id.widget_list);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        if (ACTION_TOGGLE.equals(intent.getAction())) {
            WidgetStore.toggle(context, intent.getStringExtra(EXTRA_DATE), intent.getStringExtra(EXTRA_ID));
            refreshAll(context);
        }
    }

    /** 앱 화면이 목록을 새로 보내거나, 위젯에서 체크했을 때 모든 위젯을 다시 그려요. */
    public static void refreshAll(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] ids = manager.getAppWidgetIds(new ComponentName(context, TodayWidget.class));
        if (ids == null || ids.length == 0) return;
        for (int id : ids) manager.updateAppWidget(id, build(context, id));
        manager.notifyAppWidgetViewDataChanged(ids, R.id.widget_list);
    }

    static RemoteViews build(Context context, int widgetId) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_today);
        String header = new SimpleDateFormat("M월 d일 EEEE", Locale.KOREAN).format(new Date());
        views.setTextViewText(R.id.widget_date, header);

        Intent service = new Intent(context, TodayWidgetService.class);
        service.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId);
        service.setData(Uri.parse(service.toUri(Intent.URI_INTENT_SCHEME)));
        views.setRemoteAdapter(R.id.widget_list, service);
        views.setEmptyView(R.id.widget_list, R.id.widget_empty);

        Intent open = new Intent(context, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent openPi = PendingIntent.getActivity(context, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.widget_header, openPi);
        views.setOnClickPendingIntent(R.id.widget_empty, openPi);

        Intent add = new Intent(context, MainActivity.class).setAction(ACTION_QUICK_ADD);
        add.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent addPi = PendingIntent.getActivity(context, 2, add,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.widget_add, addPi);

        // 목록의 각 줄이 날짜와 id를 채워 넣는 틀이라 변경 가능(MUTABLE)해야 해요.
        Intent toggle = new Intent(context, TodayWidget.class).setAction(ACTION_TOGGLE);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) flags |= PendingIntent.FLAG_MUTABLE;
        PendingIntent togglePi = PendingIntent.getBroadcast(context, 1, toggle, flags);
        views.setPendingIntentTemplate(R.id.widget_list, togglePi);
        return views;
    }
}
