package com.blth.newdanmaku;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.OverScroller;

/**
 * 跟手翻页容器：
 * 手指拖动时页面实时跟手（带视差、缩放、透明度），松手按滑动速度决定翻页或回弹，
 * 用 OverScroller + 减速率曲线，滚动过程连续不卡顿。
 */
public class SwipePager extends ViewGroup {

    public interface OnPageChangeListener {
        void onPageSelected(int index);
    }

    private final OverScroller scroller;
    private final int touchSlop;
    private final int minFlingVelocity;
    private VelocityTracker tracker;
    private OnPageChangeListener listener;

    private int scrollX = 0;
    private float downX, downY, lastX;
    private boolean dragging = false;
    private boolean intercepting = false;
    private boolean horizontalDrag = false;   // 只有判定为横向手势才动页面
    private float dragDx = 0f;                // 本次横向累计位移
    private int pageCount = 0;
    private boolean swipeEnabled = true;   // 关掉后只能用底部 Tab 切页，手势一律不接

    public SwipePager(Context c) {
        super(c);
        scroller = new OverScroller(c);
        ViewConfiguration vc = ViewConfiguration.get(c);
        touchSlop = vc.getScaledTouchSlop();
        minFlingVelocity = vc.getScaledMinimumFlingVelocity() * 2;
        setClipChildren(true);
        setLayerType(LAYER_TYPE_HARDWARE, null);
    }

    public SwipePager(Context c, AttributeSet a) {
        super(c, a);
        scroller = new OverScroller(c);
        ViewConfiguration vc = ViewConfiguration.get(c);
        touchSlop = vc.getScaledTouchSlop();
        minFlingVelocity = vc.getScaledMinimumFlingVelocity() * 2;
        setClipChildren(true);
        setLayerType(LAYER_TYPE_HARDWARE, null);
    }

    public void setSwipeEnabled(boolean enabled) {
        swipeEnabled = enabled;
    }

    public void setOnPageChangeListener(OnPageChangeListener l) {
        listener = l;
    }

    public int getPageCount() {
        return pageCount;
    }

    public int getCurrentPage() {
        int w = getWidth();
        if (w <= 0) return 0;
        return Math.max(0, Math.min(pageCount - 1, Math.round(scrollX / (float) w)));
    }

    public void addPage(View page) {
        addView(page);
        pageCount = getChildCount();
    }

    /** 跳页：animate=true 平滑滚过去 */
    public void setPage(int index, boolean animate) {
        int w = getWidth();
        if (w <= 0 || pageCount == 0) return;
        int target = Math.max(0, Math.min(pageCount - 1, index)) * w;
        if (animate) {
            int start = scrollX;
            int delta = target - start;
            scroller.startScroll(start, 0, delta, 0, Math.min(460, 200 + Math.abs(delta) / 3));
            invalidate();
        } else {
            scrollX = target;
            updateViews();
        }
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int w = MeasureSpec.getSize(widthSpec);
        int h = MeasureSpec.getSize(heightSpec);
        setMeasuredDimension(w, h);
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).measure(
                    MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
        }
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int w = getWidth();
        for (int i = 0; i < getChildCount(); i++) {
            View c = getChildAt(i);
            c.layout(i * w, 0, (i + 1) * w, getHeight());
        }
        updateViews();
    }

    /** 每页按离屏幕中心的距离做视差 / 缩放 / 淡出 */
    private void updateViews() {
        int w = getWidth();
        if (w <= 0) return;
        for (int i = 0; i < getChildCount(); i++) {
            View c = getChildAt(i);
            float rel = (i * w - scrollX) / (float) w;   // 0=当前页，+1=右边一页
            float abs = Math.min(1f, Math.abs(rel));
            float base = -scrollX;
            float parallax = (rel > 0 ? 1f : -1f) * abs * 0.22f * w;
            c.setTranslationX(base + parallax);
            float scale = 1f - 0.06f * abs;
            c.setScaleX(scale);
            c.setScaleY(scale);
            c.setAlpha(1f - 0.55f * abs);
        }
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        if (!swipeEnabled || pageCount <= 1) return false;
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = lastX = ev.getX();
                downY = ev.getY();
                dragging = false;
                intercepting = false;
                horizontalDrag = false;
                dragDx = 0f;
                scroller.abortAnimation();
                if (tracker == null) tracker = VelocityTracker.obtain();
                tracker.clear();
                tracker.addMovement(ev);
                break;
            case MotionEvent.ACTION_MOVE:
                float dx = Math.abs(ev.getX() - downX);
                float dy = Math.abs(ev.getY() - downY);
                // 必须先明显横向移动、且明显比纵向大，才不会把"上下滑内容"误判成翻页
                if (dx > touchSlop * 1.6f && dx > dy * 1.8f) {
                    intercepting = true;
                    dragging = true;
                    horizontalDrag = true;
                    downX = ev.getX();      // 从拦截点开始拖，避免跳一下
                    lastX = ev.getX();
                    dragDx = 0f;
                    return true;
                }
                break;
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (!swipeEnabled) return false;
        int w = getWidth();
        int maxX = Math.max(0, (pageCount - 1) * w);
        if (tracker == null) tracker = VelocityTracker.obtain();
        tracker.addMovement(ev);

        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = lastX = ev.getX();
                downY = ev.getY();
                horizontalDrag = false;
                dragDx = 0f;
                scroller.abortAnimation();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!horizontalDrag) {
                    float adx = Math.abs(ev.getX() - downX);
                    float ady = Math.abs(ev.getY() - downY);
                    if (adx > touchSlop * 1.6f && adx > ady * 1.8f) {
                        horizontalDrag = true;
                        lastX = ev.getX();
                    } else {
                        return true;   // 纵向手势：一律不碰页面
                    }
                }
                float x = ev.getX();
                float delta = lastX - x;
                lastX = x;
                dragDx += delta;
                scrollX = clampScroll(scrollX + (int) delta, maxX, w);
                updateViews();
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                tracker.computeCurrentVelocity(1000);
                float vx = tracker.getXVelocity();
                release((int) vx, maxX, w);
                if (tracker != null) {
                    tracker.recycle();
                    tracker = null;
                }
                return true;
        }
        return true;
    }

    /** 首尾页拖出时给阻尼，像 iOS 那样越拉越沉 */
    private int clampScroll(int x, int maxX, int w) {
        if (x < 0) return (int) (x * 0.35f);
        if (x > maxX) {
            int over = x - maxX;
            return maxX + (int) (over * 0.35f);
        }
        return x;
    }

    private void release(int vx, int maxX, int w) {
        int from = Math.round(scrollX / (float) w);
        // 手势本身必须真的横向挪过一小段，否则（比如只是上下滑内容时手一抖）不翻页
        if (!horizontalDrag || Math.abs(dragDx) < w * 0.06f) {
            int target = from * w;
            scroller.startScroll(scrollX, 0, target - scrollX, 0, 260);
            invalidate();
            return;
        }
        int page = Math.round(scrollX / (float) w);
        if (Math.abs(vx) > minFlingVelocity * 2 && Math.abs(dragDx) > w * 0.12f) {
            // 甩得越快，翻得越远（最多 +2 页），但不超过边界
            int extra = Math.abs(vx) > minFlingVelocity * 4 ? 2 : 1;
            page = vx < 0 ? Math.round(scrollX / (float) w) + extra
                    : Math.round(scrollX / (float) w) - extra;
        }
        page = Math.max(0, Math.min(pageCount - 1, page));
        int target = page * w;
        int start = scrollX;
        if (start < 0 || start > maxX) {
            scroller.startScroll(start, 0, target - start, 0, 380);
        } else {
            int velocity = Math.max(-6000, Math.min(6000, vx));
            scroller.fling(start, 0, velocity, 0, 0, maxX, 0, 0);
            // fling 结束后会停在中间，用目标页校正
            pendingPage = page;
        }
        invalidate();
        if (listener != null) listener.onPageSelected(page);
    }

    private int pendingPage = -1;

    @Override
    public void computeScroll() {
        if (scroller.computeScrollOffset()) {
            scrollX = scroller.getCurrX();
            updateViews();
            postInvalidateOnAnimation();
        } else if (pendingPage >= 0) {
            int w = getWidth();
            int target = pendingPage * w;
            if (scrollX != target) {
                scroller.startScroll(scrollX, 0, target - scrollX, 0, 260);
                pendingPage = -1;
                postInvalidateOnAnimation();
            } else {
                pendingPage = -1;
            }
        }
    }
}
