package io.ghx.vpn.ui;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

/** Row-major adaptive cards, row height follows its tallest card; recomputed on every measurement. */
public final class AdaptiveGrid extends ViewGroup {
    private final int minimum, maximum;
    private int columns = 1, cellWidth, gap;
    public AdaptiveGrid(Context context, int minimumDp, int maximumColumns) {
        super(context); minimum = minimumDp; maximum = maximumColumns; setClipToPadding(false);
    }
    @Override protected void onMeasure(int ws, int hs) {
        int width = MeasureSpec.getSize(ws), inner = Math.max(0, width - getPaddingLeft() - getPaddingRight());
        gap = Ui.dp(getContext(), 12);
        columns = LayoutPolicy.columns(Math.round(inner / Ui.density(getContext())), getResources().getConfiguration().fontScale, minimum, maximum);
        cellWidth = Math.max(0, (inner - (columns - 1) * gap) / columns);
        int height = getPaddingTop(), rowHeight = 0, col = 0;
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i); if (child.getVisibility() == GONE) continue;
            child.measure(MeasureSpec.makeMeasureSpec(cellWidth, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            rowHeight = Math.max(rowHeight, child.getMeasuredHeight());
            if (++col == columns) { height += rowHeight + gap; rowHeight = 0; col = 0; }
        }
        if (col > 0) height += rowHeight; else if (height > getPaddingTop()) height -= gap;
        setMeasuredDimension(width, resolveSize(height + getPaddingBottom(), hs));
    }
    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int y = getPaddingTop(), rowHeight = 0, col = 0;
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i); if (child.getVisibility() == GONE) continue;
            int x = getPaddingLeft() + col * (cellWidth + gap);
            child.layout(x, y, x + cellWidth, y + child.getMeasuredHeight());
            rowHeight = Math.max(rowHeight, child.getMeasuredHeight());
            if (++col == columns) { y += rowHeight + gap; rowHeight = 0; col = 0; }
        }
    }
    @Override protected LayoutParams generateDefaultLayoutParams() { return new LayoutParams(-1, -2); }
}
