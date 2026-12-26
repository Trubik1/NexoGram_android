package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.lerp;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.HapticFeedbackConstants;
import android.graphics.Path;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.FloatPropertyCompat;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;

import android.util.Log;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AnimatedLinearLayout;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;
import org.telegram.ui.Components.glass.GlassTabView;

import java.util.HashSet;
import java.util.Set;

import me.vkryl.android.animator.BoolAnimator;
import me.vkryl.android.animator.ListAnimator;
import me.vkryl.android.util.ClickHelper;

@SuppressLint("ViewConstructor")
/** The tab bar's glass pill floats over the content: a menu's item lifted out of the content passes under it. */
public class MainTabsLayout extends AnimatedLinearLayout implements ItemOptions.ScrimOccluder {

    @Override
    public void getScrimOcclusions(Utilities.Callback<Path> shapes) {
        if (getBackground() instanceof BlurredBackgroundDrawable) shapes.run(((BlurredBackgroundDrawable) getBackground()).getPath());
    }


    private final Theme.ResourcesProvider resourcesProvider;

    public MainTabsLayout(Context context, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        dividerPaint.setStrokeWidth(1);
    }

    private static final float[] PASS_TEXT_SIZES_DP = {12f, 12f, 10f};
    private static final int[] PASS_PADDINGS_DP = {16, 8, 4};

    private int maxWidthPx;
    private boolean fillAvailableWidth;
    private boolean swipeSelectionEnabled = true;
    private boolean drawTopDivider;

    public void setMaxWidth(int maxWidthPx) {
        if (this.maxWidthPx != maxWidthPx) {
            this.maxWidthPx = maxWidthPx;
            requestLayout();
        }
    }

    public void setFillAvailableWidth(boolean fillAvailableWidth) {
        if (this.fillAvailableWidth != fillAvailableWidth) {
            this.fillAvailableWidth = fillAvailableWidth;
            requestLayout();
        }
    }

    public void setSwipeSelectionEnabled(boolean swipeSelectionEnabled) {
        this.swipeSelectionEnabled = swipeSelectionEnabled;
    }

    public void setDrawTopDivider(boolean drawTopDivider) {
        if (this.drawTopDivider != drawTopDivider) {
            this.drawTopDivider = drawTopDivider;
            invalidate();
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        final int height = MeasureSpec.getSize(heightMeasureSpec);
        final int tabHeight = height - getPaddingTop() - getPaddingBottom();

        if (maxWidthPx > 0 && width > maxWidthPx) {
            width = maxWidthPx;
        }

        final int maxTotalWidthForTabs = width - getPaddingLeft() - getPaddingRight();
        final int minTotalWidthForTabs = Math.min(dp(320), maxTotalWidthForTabs);

        int chosenPass = PASS_TEXT_SIZES_DP.length - 1;
        float lastMeasuredTextSize = -1;
        for (int pass = 0; pass < PASS_TEXT_SIZES_DP.length; pass++) {
            if (PASS_TEXT_SIZES_DP[pass] != lastMeasuredTextSize) {
                measureTabTexts(PASS_TEXT_SIZES_DP[pass]);
                lastMeasuredTextSize = PASS_TEXT_SIZES_DP[pass];
            }
            final int padding = dp(PASS_PADDINGS_DP[pass]);
            float total = 0;
            for (int a = 0, N = getChildCount(); a < N; a++) {
                if (!isViewVisible(getChildAt(a))) continue;
                final float withMargin = tabsTextWidth[a] + padding * 2;
                total += withMargin;
            }
            final boolean fits = total <= maxTotalWidthForTabs;
            if (fits || pass == PASS_TEXT_SIZES_DP.length - 1) {
                chosenPass = pass;
                break;
            }
        }

        applyPassTextSize(chosenPass);

        final int tabPadding = dp(PASS_PADDINGS_DP[chosenPass]);

        if (fillAvailableWidth && visibleChildCount > 0) {
            final float equalWidth = maxTotalWidthForTabs / (float) visibleChildCount;
            for (int a = 0, N = getChildCount(); a < N; a++) {
                final View child = getChildAt(a);
                if (!isViewVisible(child)) {
                    tabsTextWidth[a] = tabsTextWidthWithMargin[a] = 0;
                    tabsWeight[a] = 0;
                    continue;
                }
                tabsTextWidthWithMargin[a] = equalWidth;
                tabsWeight[a] = 0;
            }
        } else {
            final int maxTabTextWidthIfEq = (maxTotalWidthForTabs / Math.max(1, visibleChildCount)) - tabPadding * 2;

            float totalWidth = 0;
            int totalWeight = 0;
            for (int a = 0, N = getChildCount(); a < N; a++) {
                final View child = getChildAt(a);
                if (!isViewVisible(child)) {
                    tabsTextWidth[a] = tabsTextWidthWithMargin[a] = 0;
                    tabsWeight[a] = 0;
                    continue;
                }

                tabsTextWidthWithMargin[a] = tabsTextWidth[a] + tabPadding * 2;
                tabsWeight[a] = tabsTextWidthWithMargin[a] > (maxTabTextWidthIfEq + tabPadding * 2) ? 0 : 1;

                totalWidth += tabsTextWidthWithMargin[a];
                totalWeight += tabsWeight[a];
            }

            if (visibleChildCount > 0) {
                float preferredEqualWidth = biggestTabTextWidth + dp(16) * 2;
                float fillEqualWidth = minTotalWidthForTabs / (float) visibleChildCount;

                if (preferredEqualWidth < fillEqualWidth) {
                    totalWidth = 0;
                    totalWeight = -1;
                    for (int a = 0, N = getChildCount(); a < N; a++) {
                        if (isViewVisible(getChildAt(a))) {
                            tabsTextWidthWithMargin[a] = preferredEqualWidth;
                            totalWidth += preferredEqualWidth;
                            tabsWeight[a] = 0;
                        }
                    }
                } else {
                    boolean canBeEqual = true;
                    for (int a = 0, N = getChildCount(); a < N; a++) {
                        if (isViewVisible(getChildAt(a)) && tabsTextWidth[a] + dp(13) * 2 > fillEqualWidth) {
                            canBeEqual = false;
                            break;
                        }
                    }
                    if (canBeEqual) {
                        totalWidth = 0;
                        totalWeight = 0;
                        for (int a = 0, N = getChildCount(); a < N; a++) {
                            if (isViewVisible(getChildAt(a))) {
                                tabsTextWidthWithMargin[a] = fillEqualWidth;
                                totalWidth += fillEqualWidth;
                                tabsWeight[a] = 0;
                            }
                        }
                    }
                }
            }

            if (totalWeight == 0) {
                for (int a = 0, N = getChildCount(); a < N; a++) {
                    tabsWeight[a] = isViewVisible(getChildAt(a)) ? 1 : 0;
                }
                totalWeight = visibleChildCount;
            }

            if (totalWidth > maxTotalWidthForTabs) {
                final float m = maxTotalWidthForTabs / totalWidth;
                for (int a = 0, N = getChildCount(); a < N; a++) {
                    tabsTextWidthWithMargin[a] *= m;
                }
            } else if (totalWidth < minTotalWidthForTabs && totalWeight > 0) {
                final float growW = minTotalWidthForTabs - totalWidth;
                final float growP = growW / totalWeight;

                for (int a = 0, N = getChildCount(); a < N; a++) {
                    tabsTextWidthWithMargin[a] += growP * tabsWeight[a];
                }
            }
        }

        int l = 0;
        for (int a = 0, N = getChildCount(); a < N; a++) {
            if (!isViewVisible(getChildAt(a))) {
                continue;
            }

            tabsWidth[a] = Math.round(tabsTextWidthWithMargin[a]);
            tabsLeftPos[a] = l;
            l += tabsWidth[a];
        }
        setMeasuredDimension(l + getPaddingLeft() + getPaddingRight(), height);
        for (int a = 0, N = getChildCount(); a < N; a++) {
            final View child = getChildAt(a);
            child.measure(
                MeasureSpec.makeMeasureSpec(tabsWidth[a], MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(tabHeight, MeasureSpec.EXACTLY));
        }

        calculateTotalSizesAfterMeasure();
    }

    public interface Tab {
        float measureTextWidth();
        default float measureTextWidth(float textSizeDp) { return measureTextWidth(); }
        default void setTextSizeDp(float textSizeDp) {}
    }



    // fills tabsTextWidth[] and return visible child count;

    private float[] tabsTextWidth;
    private float[] tabsTextWidthWithMargin;
    private int[] tabsWeight;
    private int[] tabsWidth;

    private int[] tabsLeftPos;


    private int visibleChildCount;
    private int biggestTabTextWidth;

    private void measureTabTexts(float textSizeDp) {
        final int childCount = getChildCount();
        if (tabsTextWidth == null || tabsTextWidth.length < childCount) {
            tabsTextWidth = new float[childCount];
            tabsTextWidthWithMargin = new float[childCount];
            tabsWeight = new int[childCount];
            tabsLeftPos = new int[childCount];
            tabsWidth = new int[childCount];
        }

        float maxTabWidthF = 0;
        int index = 0;

        for (int a = 0; a < childCount; a++) {
            final View child = getChildAt(a);
            if (!isViewVisible(child)) {
                tabsTextWidth[a] = -1;
                continue;
            }

            final float tabWidth;
            if (child instanceof MainTabsLayout.Tab) {
                tabWidth = ((MainTabsLayout.Tab) child).measureTextWidth(textSizeDp);
            } else {
                tabWidth = 0;
            }

            tabsTextWidth[a] = tabWidth;
            maxTabWidthF = Math.max(maxTabWidthF, tabWidth);
            index++;
        }

        biggestTabTextWidth = (int) Math.ceil(maxTabWidthF);
        visibleChildCount = index;
    }

    private void applyPassTextSize(int pass) {
        final float textSizeDp = PASS_TEXT_SIZES_DP[pass];
        for (int a = 0, N = getChildCount(); a < N; a++) {
            final View child = getChildAt(a);
            if (child instanceof MainTabsLayout.Tab) {
                ((MainTabsLayout.Tab) child).setTextSizeDp(textSizeDp);
            }
        }
    }

    @Override
    protected void setChildVisibilityFactor(View view, float factor) {
        final float s = lerp(0.7f, 1f, factor);
        view.setAlpha(factor);
        view.setScaleX(s);
        view.setScaleY(s);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        checkVisualWidth();
        syncDropletAfterLayout();
    }

    @Override
    protected void onItemsChanged() {
        super.onItemsChanged();
        checkVisualWidth();
    }

    private void checkVisualWidth() {
        for (int a = 0, N = getEntriesCount(); a < N; a++) {
            final ListAnimator.Entry<Holder> entry = getEntry(a);
            final float width = entry.getRectF().width();
            ((GlassTabView) entry.item.view).setVisualWidth(width);
        }
    }








    public void setTabSelected(View tab, boolean animated) {
        for (int a = 0, N = getChildCount(); a < N; a++) {
            final View child = getChildAt(a);
            if (child instanceof GlassTabView) {
                ((GlassTabView) child).setSelected(child == tab, animated);
            }
        }
    }

    private View findSelectedTab() {
        for (int a = 0, N = getChildCount(); a < N; a++) {
            final View child = getChildAt(a);
            if (child.getVisibility() != View.VISIBLE) {
                continue;
            }

            if (child instanceof GlassTabView) {
                if (((GlassTabView) child).isTabSelected()) {
                    return child;
                }
            }
        }
        return null;
    }

    private final Runnable restoreDrawSelector = () -> setSkipDrawSelector(!drawTopDivider);

    private boolean drawCustomSelector;
    private void setSkipDrawSelector(boolean skipDrawSelector) {
        drawCustomSelector = skipDrawSelector && drawTopDivider;
        if (drawCustomSelector) {
            selectorPaint.setColor(Theme.multAlpha(Theme.getColor(Theme.key_glass_tabSelected, resourcesProvider), 0.09f));
        }
        for (int a = 0, N = getChildCount(); a < N; a++) {
            final View child = getChildAt(a);
            if (child.getVisibility() != View.VISIBLE) {
                continue;
            }

            if (child instanceof GlassTabView) {
                ((GlassTabView) child).setSkipDrawSelector(skipDrawSelector);
            }
        }
        invalidate();
    }







    @Override
    protected void dispatchDraw(@NonNull Canvas canvas) {
        if (!drawTopDivider) {
            drawDroplet(canvas);
        } else if (drawCustomSelector) {
            final float x = animatedLongSelectedViewCenterX + animatedLongSelectedViewOffsetX;
            final float sWidth = getInterpolatedWidthByX(x, this);
            final float sHeight = getHeight() - getPaddingTop() - getPaddingBottom();

            canvas.drawRoundRect(
                    x - sWidth / 2f, (getHeight() - sHeight) / 2f,
                    x + sWidth / 2f, (getHeight() + sHeight) / 2f,
                    sHeight / 2f, sHeight / 2f, selectorPaint);
        }

        super.dispatchDraw(canvas);

        if (drawTopDivider) {
            dividerPaint.setColor(Theme.getDividerColor(resourcesProvider));
            canvas.drawLine(0, 1, getMeasuredWidth(), 1, dividerPaint);
        }
    }

    // ---- Sliding Elastic Liquid Glass Droplet ("шарик") ----
    private final Paint dropletFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dropletGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dropletRimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF dropletRect = new RectF();
    private boolean dropletInitialized;
    private float dropletLeft;
    private float dropletRight;
    private float dropletTargetWidth;
    private View dropletTargetView;
    private float dropletLastH = -1f;
    private boolean dropletLastDark;
    private boolean dropletGestureActive;

    private final SpringAnimation dropletLeftSpring = new SpringAnimation(this, new FloatPropertyCompat<MainTabsLayout>("dropletLeft") {
        @Override
        public float getValue(MainTabsLayout object) {
            return object.dropletLeft;
        }

        @Override
        public void setValue(MainTabsLayout object, float value) {
            object.dropletLeft = value;
            object.invalidate();
        }
    });

    private final SpringAnimation dropletRightSpring = new SpringAnimation(this, new FloatPropertyCompat<MainTabsLayout>("dropletRight") {
        @Override
        public float getValue(MainTabsLayout object) {
            return object.dropletRight;
        }

        @Override
        public void setValue(MainTabsLayout object, float value) {
            object.dropletRight = value;
            object.invalidate();
        }
    });

    {
        dropletLeftSpring.setMinimumVisibleChange(0.5f);
        dropletRightSpring.setMinimumVisibleChange(0.5f);
        dropletLeftSpring.setSpring(new SpringForce(0f).setStiffness(340f).setDampingRatio(0.62f));
        dropletRightSpring.setSpring(new SpringForce(0f).setStiffness(340f).setDampingRatio(0.62f));
    }

    public void clearDropletGesture() {
        dropletGestureActive = false;
        View target = findSelectedTab();
        if (target == null) {
            target = dropletTargetView;
        }
        if (target != null && target.getVisibility() == View.VISIBLE && target.getWidth() > 0) {
            setDropletTarget(target, true);
        }
    }

    public void setDropletTarget(@Nullable View target, boolean animated) {
        if (target == null) {
            return;
        }
        dropletTargetView = target;
        dropletGestureActive = false;
        if (target.getWidth() <= 0) {
            invalidate();
            return;
        }
        final float tLeft = target.getX();
        final float tRight = tLeft + target.getWidth();
        dropletTargetWidth = Math.max(dp(44), tRight - tLeft);

        if (!animated || !dropletInitialized) {
            dropletLeftSpring.cancel();
            dropletRightSpring.cancel();
            dropletLeft = tLeft;
            dropletRight = tRight;
            dropletInitialized = true;
            invalidate();
            return;
        }

        final float curLeft = dropletLeft;
        final float curRight = dropletRight;
        final boolean alreadyAtTarget = Math.abs(curLeft - tLeft) < 1f && Math.abs(curRight - tRight) < 1f;
        final boolean springsAlreadyTargeting = dropletLeftSpring.isRunning()
                && dropletRightSpring.isRunning()
                && Math.abs(dropletLeftSpring.getSpring().getFinalPosition() - tLeft) < 1f
                && Math.abs(dropletRightSpring.getSpring().getFinalPosition() - tRight) < 1f;
        if (alreadyAtTarget || springsAlreadyTargeting) {
            return;
        }

        final float curCenter = (curLeft + curRight) * 0.5f;
        final float newCenter = (tLeft + tRight) * 0.5f;
        final boolean movingRight = newCenter >= curCenter;
        final float dist = Math.abs(newCenter - curCenter);
        // Uniform crisp liquid bounce across ALL tab pairs (Contacts <-> Settings == Chats <-> Profile)
        dropletLeftSpring.getSpring()
                .setStiffness(movingRight ? 460f : 760f)
                .setDampingRatio(movingRight ? 0.68f : 0.58f);
        dropletRightSpring.getSpring()
                .setStiffness(movingRight ? 760f : 460f)
                .setDampingRatio(movingRight ? 0.58f : 0.68f);

        final float kick = Math.max(dp(420), Math.min(dp(820), dist * 5.2f));
        if (movingRight) {
            dropletRightSpring.setStartVelocity(kick);
            dropletLeftSpring.setStartVelocity(kick * 0.25f);
        } else {
            dropletLeftSpring.setStartVelocity(-kick);
            dropletRightSpring.setStartVelocity(-kick * 0.25f);
        }

        dropletLeftSpring.animateToFinalPosition(tLeft);
        dropletRightSpring.animateToFinalPosition(tRight);
    }

    public void setDropletGesture(@NonNull View leftTab, @NonNull View rightTab, float fraction) {
        if (leftTab.getWidth() <= 0 || rightTab.getWidth() <= 0) {
            return;
        }
        dropletGestureActive = true;
        dropletLeftSpring.cancel();
        dropletRightSpring.cancel();
        final float l0 = leftTab.getX();
        final float r0 = l0 + leftTab.getWidth();
        final float l1 = rightTab.getX();
        final float r1 = l1 + rightTab.getWidth();
        // Smooth rubber stretch peaking in the middle of the swipe
        final float stretch = (float) Math.sin(Math.max(0f, Math.min(1f, fraction)) * Math.PI);
        final float fastF = Math.min(1f, fraction * 1.18f);
        final float slowF = Math.max(0f, (fraction - 0.14f) / 0.86f);
        dropletLeft = lerp(l0, l1, slowF);
        dropletRight = lerp(r0, r1, fastF);
        dropletTargetWidth = Math.max(dp(44), lerp(r0 - l0, r1 - l1, fraction));
        if (stretch > 0.01f) {
            final float extra = Math.min(dp(10), stretch * dp(8));
            dropletLeft = Math.max(getPaddingLeft(), dropletLeft - extra * 0.2f);
            dropletRight = Math.min(getWidth() - getPaddingRight(), dropletRight + extra * 0.2f);
        }
        dropletInitialized = true;
        invalidate();
    }

    private void syncDropletAfterLayout() {
        if (drawTopDivider) {
            return;
        }
        View target = dropletTargetView != null && dropletTargetView.getVisibility() == View.VISIBLE
                ? dropletTargetView
                : findSelectedTab();
        if (target != null && target.getWidth() > 0) {
            if (!dropletInitialized) {
                setDropletTarget(target, false);
            } else if (!dropletGestureActive && !isInLongPress && !dropletLeftSpring.isRunning() && !dropletRightSpring.isRunning()) {
                dropletLeft = target.getX();
                dropletRight = dropletLeft + target.getWidth();
                dropletTargetWidth = Math.max(dp(44), dropletRight - dropletLeft);
            }
        }
    }

    private void drawDroplet(@NonNull Canvas canvas) {
        if (!dropletInitialized) {
            syncDropletAfterLayout();
        }
        if (!dropletInitialized) {
            return;
        }
        if (!dropletGestureActive && !isInLongPress && !dropletLeftSpring.isRunning() && !dropletRightSpring.isRunning()) {
            View actual = findSelectedTab();
            if (actual == null) {
                actual = dropletTargetView;
            }
            if (actual != null && actual.getVisibility() == View.VISIBLE && actual.getWidth() > 0) {
                final float expectedL = actual.getX();
                final float expectedR = expectedL + actual.getWidth();
                if (Math.abs(dropletLeft - expectedL) > 2f || Math.abs(dropletRight - expectedR) > 2f) {
                    dropletTargetView = actual;
                    dropletLeft = expectedL;
                    dropletRight = expectedR;
                    dropletTargetWidth = Math.max(dp(44), expectedR - expectedL);
                }
            }
        }
        final float minX = getPaddingLeft();
        final float maxX = getWidth() - getPaddingRight();
        final float left = Math.max(minX, Math.min(dropletLeft, dropletRight));
        final float right = Math.min(maxX, Math.max(dropletLeft, dropletRight));
        final float baseH = getHeight() - getPaddingTop() - getPaddingBottom();
        if (right <= left || baseH <= 0) {
            return;
        }

        final float curW = right - left;
        final float excess = Math.max(0f, curW - Math.max(dp(48), dropletTargetWidth));
        final float squash = Math.min(dp(5.5f), excess * 0.085f);
        final float top = getPaddingTop() + squash;
        final float bottom = getHeight() - getPaddingBottom() - squash;
        final float h = bottom - top;
        if (h <= 0) {
            return;
        }

        dropletRect.set(left, top, right, bottom);
        final float radius = h * 0.5f;
        final boolean isDark = AndroidUtilities.computePerceivedBrightness(
                Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider)) < 0.5f;

        if (Math.abs(dropletLastH - h) > 0.5f || dropletLastDark != isDark) {
            dropletLastH = h;
            dropletLastDark = isDark;
            dropletFillPaint.setShader(new LinearGradient(
                    0, top, 0, bottom,
                    isDark ? new int[]{0x30FFFFFF, 0x16FFFFFF, 0x0CFFFFFF}
                           : new int[]{0x66FFFFFF, 0x38FFFFFF, 0x22FFFFFF},
                    new float[]{0f, 0.55f, 1f},
                    Shader.TileMode.CLAMP
            ));
            dropletRimPaint.setStyle(Paint.Style.STROKE);
            dropletRimPaint.setStrokeWidth(AndroidUtilities.dpf2(0.85f));
            dropletRimPaint.setShader(new LinearGradient(
                    0, top, 0, bottom,
                    isDark ? new int[]{0x62FFFFFF, 0x18FFFFFF, 0x34FFFFFF}
                           : new int[]{0xAAFFFFFF, 0x28FFFFFF, 0x44FFFFFF},
                    new float[]{0f, 0.48f, 1f},
                    Shader.TileMode.CLAMP
            ));
        }

        // Subtle tinted inner glass body so the droplet reads clearly over both dark & light pages
        final int accent = Theme.getColor(Theme.key_glass_tabSelected, resourcesProvider);
        dropletGlowPaint.setColor(Theme.multAlpha(accent, isDark ? 0.14f : 0.11f));
        canvas.drawRoundRect(dropletRect, radius, radius, dropletGlowPaint);
        canvas.drawRoundRect(dropletRect, radius, radius, dropletFillPaint);
        canvas.drawRoundRect(dropletRect, radius, radius, dropletRimPaint);
    }


    final Paint selectorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    final Paint dividerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    final SpringAnimation scaleX = new SpringAnimation(this, DynamicAnimation.SCALE_X, 1f);
    final SpringAnimation scaleY = new SpringAnimation(this, DynamicAnimation.SCALE_Y, 1f);

    final SpringAnimation selectedTabPositionOffsetX = new SpringAnimation(this, new FloatPropertyCompat<MainTabsLayout>("selectedTabPositionOffsetX") {
        @Override
        public float getValue(MainTabsLayout object) {
            return object.animatedLongSelectedViewOffsetX;
        }

        @Override
        public void setValue(MainTabsLayout object, float value) {
            object.animatedLongSelectedViewOffsetX = value;
            object.invalidate();
        }
    });
    final SpringAnimation selectedTabPositionX = new SpringAnimation(this, new FloatPropertyCompat<MainTabsLayout>("selectedTabPositionX") {
        @Override
        public float getValue(MainTabsLayout object) {
            return object.animatedLongSelectedViewCenterX;
        }

        @Override
        public void setValue(MainTabsLayout object, float value) {
            object.animatedLongSelectedViewCenterX = value;
            object.invalidate();
        }
    });

    {
        selectedTabPositionOffsetX.setSpring(new SpringForce(1)
            .setStiffness(SpringForce.STIFFNESS_MEDIUM)
            .setDampingRatio(SpringForce.DAMPING_RATIO_LOW_BOUNCY));
        scaleX.setSpring(new SpringForce(1f)
            .setStiffness(250)
            .setDampingRatio(0.25f));
        scaleY.setSpring(new SpringForce(1f)
            .setStiffness(250)
            .setDampingRatio(0.25f));
        selectedTabPositionX.setSpring(new SpringForce(1f)
            .setStiffness(SpringForce.STIFFNESS_MEDIUM)
            .setDampingRatio(SpringForce.DAMPING_RATIO_LOW_BOUNCY));
    }

    private float animatedLongSelectedViewCenterX;
    private float animatedLongSelectedViewOffsetX;

    private boolean isInLongPress;
    private float lastLongSelectedViewCenterX;
    private float lastLongSelectedViewWidth;
    private View lastLongSelectedView;
    private View touchStartView;
    private float touchStartX;
    private float touchStartY;
    private long touchStartTime;
    private boolean manuallyStartedLongMove;




    public static View findChildUnder(ViewGroup parent, float x, float y) {
        for (int i = parent.getChildCount() - 1; i >= 0; i--) {
            View child = parent.getChildAt(i);

            if (child.getVisibility() != View.VISIBLE) continue;

            if (x >= child.getLeft() && x <= child.getRight()
                    && y >= child.getTop() && y <= child.getBottom()) {
                return child;
            }
        }
        return null;
    }

    private void checkLongMove(float x_, float y, boolean start, boolean end) {
        final float x = clampXToChildrenCenters(x_, this);
        final View found = findNearestVisibleChildByX(x, this);
        if (start) {
            View selected = findSelectedTab();
            if (selected != null) {
                animatedLongSelectedViewCenterX = selected.getX() + selected.getWidth() / 2f;
                animatedLongSelectedViewOffsetX = animatedLongSelectedViewCenterX - x;
                selectedTabPositionOffsetX.animateToFinalPosition(0);
                if (selected != found && found != null) {
                    found.performClick();
                }
            }
            selectedTabPositionX.cancel();
        }

        if (!end) {
            animatedLongSelectedViewCenterX = x;
            if (!drawTopDivider) {
                final float sWidth = getInterpolatedWidthByX(x, this);
                dropletLeftSpring.cancel();
                dropletRightSpring.cancel();
                dropletLeft = x - sWidth * 0.5f;
                dropletRight = x + sWidth * 0.5f;
                dropletTargetWidth = Math.max(dp(44), sWidth);
                dropletInitialized = true;
            }
            invalidate();
        }

        if (found != null) {
            lastLongSelectedView = found;
            setTabSelected(found, true);

            if (end) {
                final float vw = found.getWidth();
                final float cx = found.getX() + vw / 2f;
                if (!drawTopDivider) {
                    setDropletTarget(found, true);
                } else if (lastLongSelectedViewWidth != vw || lastLongSelectedViewCenterX != cx) {
                    selectedTabPositionX.animateToFinalPosition(cx);
                }
            }
        }
    }

    private final Set<View> tabsWithIgnoreClick = new HashSet<>();
    public void addTabToIgnoreClick(View v) {
        tabsWithIgnoreClick.add(v);
    }

    private final BoolAnimator animatorIsScaled = new BoolAnimator(0, (a, factor, c, g) -> {
        setScaleX(lerp(1, 1.019f, factor));
        setScaleY(lerp(1, 1.019f, factor));
    }, CubicBezierInterpolator.EASE_OUT_QUINT, 380);

    // extera
    private void startTabsLongMove(float x, float y) {
        if (!swipeSelectionEnabled) {
            return;
        }
        checkPivot(this, x, y);
        isInLongPress = true;
        AndroidUtilities.cancelRunOnUIThread(restoreDrawSelector);
        setSkipDrawSelector(true);
        checkLongMove(x, y, true, false);
        invalidate();
        animatorIsScaled.setValue(true, true);
    }

    private void finishTabsLongMove(float x, float y, boolean apply) {
        checkPivot(this, x, y);
        checkLongMove(x, y, false, true);
        isInLongPress = false;
        manuallyStartedLongMove = false;
        AndroidUtilities.runOnUIThread(restoreDrawSelector, 450);
        if (apply && lastLongSelectedView != null) {
            lastLongSelectedView.performClick();
        }
        lastLongSelectedView = null;
        invalidate();
        animatorIsScaled.setValue(false, true);
    }
    // extera

    private final ClickHelper clickHelper = new ClickHelper(new ClickHelper.Delegate() {
        @Override
        public boolean needClickAt(View view, float x, float y) {
            lastLongSelectedView = null;
            final View found = findChildUnder(MainTabsLayout.this, x, y);
            return found != null && !tabsWithIgnoreClick.contains(found);
        }

        @Override
        public void onClickAt(View view, float x, float y) {
        }

        @Override
        public boolean needLongPress(float x, float y) {
            return false;
        }

        @Override
        public boolean needCancelTouchBySlopMove() {
            return false;
        }


        @Override
        public boolean onLongPressRequestedAt(View view, float x, float y) {
            startTabsLongMove(x, y);
            return true;
        }

        @Override
        public void onLongPressMove(View view, MotionEvent e, float x, float y, float startX, float startY) {
            checkPivot(view, x, y);
            checkLongMove(x, y, false, false);
            invalidate();
        }

        @Override
        public void onLongPressFinish(View view, float x, float y) {
            finishTabsLongMove(x, y, true);
        }

        @Override
        public void onLongPressCancelled(View view, float x, float y) {
            finishTabsLongMove(x, y, false);
        }

        @Override
        public void onClickTouchDown(View view, float x, float y) {
        }

        @Override
        public void onClickTouchMove(View view, float x, float y) {
            if (isInLongPress) {
                checkPivot(view, x, y);
            }
        }

        @Override
        public void onClickTouchUp(View view, float x, float y) {
        }
    });

    @Override
    public void setScaleY(float scaleY) {
        super.setScaleY(scaleY);
        checkLayerType();
    }

    @Override
    public void setScaleX(float scaleX) {
        super.setScaleX(scaleX);
        checkLayerType();
    }

    private void checkLayerType() {
        final int layerType = Math.abs(getScaleX() - 1f) < 0.0001f && Math.abs(getScaleY() - 1f) < 0.0001f ?
            View.LAYER_TYPE_NONE : View.LAYER_TYPE_HARDWARE;

        if (getLayerType() != layerType) {
            setLayerType(layerType, null);
            invalidate();
        }
    }


    private void checkPivot(View view, float x, float y) {
        float w = view.getWidth();
        float h = view.getHeight();

        if (w <= 0f || h <= 0f) {
            return;
        }

        float cx = w * 0.5f;
        float cy = h * 0.5f;

        float dx = x - cx;
        float dy = y - cy;

        float halfW = w * 0.5f;
        float halfH = h * 0.5f;

        float nx = dx / halfW;
        float ny = dy / halfH;

        float r = (float) Math.sqrt(nx * nx + ny * ny);

        float pivotX;
        float pivotY;

        if (r > 1e-4f) {
            float mappedR = 1.5f * r / (r + 0.5f);

            float scale = mappedR / r;
            pivotX = cx + dx * scale;
            pivotY = cy + dy * scale;
        } else {
            pivotX = cx;
            pivotY = cy;
        }

        pivotX = lerp(cx, pivotX, 0.95f);
        pivotY = lerp(cy, pivotY, 2.83f);

        view.setPivotX(pivotX);
        view.setPivotY(pivotY);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        // extera
        if (swipeSelectionEnabled) {
            final int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                touchStartX = ev.getX();
                touchStartY = ev.getY();
                touchStartTime = ev.getEventTime();
                touchStartView = findChildUnder(this, touchStartX, touchStartY);
                manuallyStartedLongMove = false;
            } else if (action == MotionEvent.ACTION_MOVE) {
                if (manuallyStartedLongMove) {
                    checkPivot(this, ev.getX(), ev.getY());
                    checkLongMove(ev.getX(), ev.getY(), false, false);
                    invalidate();
                    return true;
                } else if (touchStartView instanceof GlassTabView glassTabView
                        && glassTabView.isTabSelected()
                        && ev.getEventTime() - touchStartTime < ViewConfiguration.getLongPressTimeout()) {
                    final float dx = ev.getX() - touchStartX;
                    final float dy = ev.getY() - touchStartY;
                    final float tabsSwipeDistance = Math.max(dp(24), AndroidUtilities.getPixelsInCM(0.3f, true));
                    if (Math.abs(dx) > tabsSwipeDistance && Math.abs(dx) > Math.abs(dy)) {
                        clickHelper.cancel(this, ev.getX(), ev.getY());
                        touchStartView.cancelLongPress();
                        touchStartView.setPressed(false);
                        if (getParent() != null) {
                            getParent().requestDisallowInterceptTouchEvent(true);
                        }
                        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                        manuallyStartedLongMove = true;
                        startTabsLongMove(touchStartX, touchStartY);
                        checkPivot(this, ev.getX(), ev.getY());
                        checkLongMove(ev.getX(), ev.getY(), false, false);
                        return true;
                    }
                }
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                if (manuallyStartedLongMove) {
                    finishTabsLongMove(ev.getX(), ev.getY(), action == MotionEvent.ACTION_UP);
                    return true;
                }
            }
        }
        // extera
        clickHelper.onTouchEvent(this, ev);
        return super.dispatchTouchEvent(ev);
    }


    private static float clampXToChildrenCenters(float x, ViewGroup parent) {
        if (parent == null || parent.getChildCount() == 0) {
            return x;
        }

        float min = Float.MAX_VALUE;
        float max = -Float.MAX_VALUE;
        boolean found = false;

        for (int i = 0; i < parent.getChildCount(); i++) {
            View view = parent.getChildAt(i);
            if (view == null || view.getVisibility() != View.VISIBLE) {
                continue;
            }

            float centerX = view.getX() + view.getWidth() * 0.5f;

            if (centerX < min) min = centerX;
            if (centerX > max) max = centerX;

            found = true;
        }

        if (!found) {
            return x;
        }

        if (x < min) return min;
        if (x > max) return max;
        return x;
    }

    @Nullable
    private static View findNearestVisibleChildByX(float x, ViewGroup parent) {
        if (parent == null || parent.getChildCount() == 0) {
            return null;
        }

        View nearest = null;
        float nearestDistance = Float.MAX_VALUE;

        for (int i = 0; i < parent.getChildCount(); i++) {
            View view = parent.getChildAt(i);
            if (view == null || view.getVisibility() != View.VISIBLE) {
                continue;
            }

            float centerX = view.getX() + view.getWidth() * 0.5f;
            float distance = Math.abs(centerX - x);

            if (distance < nearestDistance) {
                nearestDistance = distance;
                nearest = view;
            }
        }

        return nearest;
    }

    private static float getInterpolatedWidthByX(float x, ViewGroup parent) {
        if (parent == null || parent.getChildCount() == 0) {
            return 0f;
        }

        View left = null;
        View right = null;

        for (int i = 0; i < parent.getChildCount(); i++) {
            View view = parent.getChildAt(i);
            if (view == null || view.getVisibility() != View.VISIBLE) {
                continue;
            }

            float centerX = view.getX() + view.getWidth() * 0.5f;

            if (centerX <= x && (left == null || centerX > getCenterX(left))) {
                left = view;
            }

            if (centerX >= x && (right == null || centerX < getCenterX(right))) {
                right = view;
            }
        }

        if (left == null && right == null) {
            return 0f;
        }

        if (left == null) {
            return right.getWidth();
        }

        if (right == null) {
            return left.getWidth();
        }

        float leftX = getCenterX(left);
        float rightX = getCenterX(right);

        if (left == right || leftX == rightX) {
            return left.getWidth();
        }

        float ratio = (x - leftX) / (rightX - leftX);
        return lerp(left.getWidth(), right.getWidth(), ratio);
    }

    private static float getCenterX(View v) {
        return v.getX() + v.getWidth() * 0.5f;
    }
}
