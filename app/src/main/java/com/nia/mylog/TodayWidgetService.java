package com.nia.mylog;

import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.StrikethroughSpan;
import android.text.style.StyleSpan;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;

import java.util.ArrayList;
import java.util.List;

/** 위젯 목록의 줄을 하나씩 만들어 주는 서비스예요. */
public class TodayWidgetService extends RemoteViewsService {
    @Override
    public RemoteViewsFactory onGetViewFactory(Intent intent) {
        return new Factory(getApplicationContext());
    }

    static final class Factory implements RemoteViewsFactory {
        private final Context context;
        private List<WidgetStore.Item> items = new ArrayList<>();
        private String date = WidgetStore.today();

        Factory(Context context) { this.context = context; }

        @Override public void onCreate() { }
        @Override public void onDestroy() { items.clear(); }

        @Override
        public void onDataSetChanged() {
            date = WidgetStore.today();
            items = WidgetStore.items(context, date);
        }

        @Override public int getCount() { return items.size(); }

        @Override
        public RemoteViews getViewAt(int position) {
            RemoteViews row = new RemoteViews(context.getPackageName(), R.layout.widget_item);
            if (position < 0 || position >= items.size()) return row;
            WidgetStore.Item it = items.get(position);
            boolean done = it.toggle && it.isDone();
            row.setTextViewText(R.id.item_sym, done ? "×" : it.sym);

            String label = (it.pri ? "* " : "") + it.text;
            SpannableString text = new SpannableString(label);
            if (done) text.setSpan(new StrikethroughSpan(), 0, label.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            else if (it.pri) text.setSpan(new StyleSpan(Typeface.BOLD), 0, label.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            row.setTextViewText(R.id.item_text, text);
            int color = context.getColor(done ? R.color.faint : R.color.ink);
            row.setTextColor(R.id.item_text, color);
            row.setTextColor(R.id.item_sym, color);

            if (it.toggle) {
                Intent fill = new Intent();
                fill.putExtra(TodayWidget.EXTRA_DATE, date);
                fill.putExtra(TodayWidget.EXTRA_ID, it.id);
                row.setOnClickFillInIntent(R.id.item_root, fill);
            }
            return row;
        }

        @Override public RemoteViews getLoadingView() { return null; }
        @Override public int getViewTypeCount() { return 1; }
        @Override public long getItemId(int position) { return position; }
        @Override public boolean hasStableIds() { return false; }
    }
}
