/*
 * Copyright (C) 2010 The Android Open Source Project
 * modified
 * SPDX-License-Identifier: Apache-2.0 AND GPL-3.0-only
 */

package helium314.keyboard.keyboard;

import static helium314.keyboard.keyboard.KeyboardTheme.STYLE_GLASS;
import static helium314.keyboard.keyboard.KeyboardTheme.STYLE_ROUNDED;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Paint.Align;
import android.graphics.Path;
import android.graphics.Picture;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.NinePatchDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.util.Log;
import android.view.View;

import androidx.annotation.ChecksSdkIntAtLeast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import helium314.keyboard.keyboard.emoji.EmojiPageKeyboardView;
import helium314.keyboard.keyboard.internal.GlassCalloutItemDrawable;
import helium314.keyboard.keyboard.internal.GlassKeyDrawable;
import helium314.keyboard.keyboard.internal.KeyLight;
import helium314.keyboard.keyboard.internal.KeySparkle;
import helium314.keyboard.keyboard.internal.KeyDrawParams;
import helium314.keyboard.keyboard.internal.KeyVisualAttributes;
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode;
import helium314.keyboard.latin.BuildConfig;
import helium314.keyboard.latin.R;
import helium314.keyboard.latin.common.ColorType;
import helium314.keyboard.latin.common.Colors;
import helium314.keyboard.latin.common.Constants;
import helium314.keyboard.latin.common.StringUtilsKt;
import helium314.keyboard.latin.settings.Defaults;
import helium314.keyboard.latin.settings.Settings;
import helium314.keyboard.latin.suggestions.MoreSuggestions;
import helium314.keyboard.latin.suggestions.MoreSuggestionsView;
import helium314.keyboard.latin.utils.KtxKt;
import helium314.keyboard.latin.utils.TypefaceUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;

/** A view that renders a virtual {@link Keyboard}. */
// todo: this ThemeStyle-dependent stuff really should not be in here!
public class KeyboardView extends View {
    // XML attributes
    private final KeyVisualAttributes mKeyVisualAttributes;
    // Default keyLabelFlags from {@link KeyboardTheme}.
    // Currently only "alignHintLabelToBottom" is supported.
    private final int mDefaultKeyLabelFlags;
    private final float mKeyHintLetterPadding;
    private final String mKeyPopupHintLetter;
    private final float mKeyPopupHintLetterPadding;
    private final float mKeyShiftedLetterHintPadding;
    private final float mKeyTextShadowRadius;
    private final float mVerticalCorrection;
    private final Drawable mKeyBackground;
    private final Drawable mFunctionalKeyBackground;
    private final Drawable mActionKeyBackground;
    private final Drawable mSpacebarBackground;
    private final float mSpacebarIconWidthRatio;
    private final Rect mKeyBackgroundPadding = new Rect();
    private KeyLight mKeyLight; // Keyboard: the light of easter eggs 4 and 5, null until the first one
    private static final float KET_TEXT_SHADOW_RADIUS_DISABLED = -1.0f;
    private final Colors mColors;
    // Keyboard: Glass keeps Rounded's label places; the same STYLE_ROUNDED check as upstream
    // (https://github.com/HeliBorg/HeliBoard/blob/main/app/src/main/java/helium314/keyboard/keyboard/KeyboardView.java)
    private final boolean mIsRoundedStyle;
    private float mKeyScaleForText;
    protected float mFontSizeMultiplier;
    protected float mHintFontSizeMultiplier;

    // The maximum key label width in the proportion to the key width.
    private static final float MAX_LABEL_RATIO = 0.90f;

    // Main keyboard
    // TODO: Consider having a dummy keyboard object to make this @NonNull
    @Nullable
    private Keyboard mKeyboard;
    @NonNull
    private final KeyDrawParams mKeyDrawParams = new KeyDrawParams();

    // Drawing
    /** True if all keys should be drawn */
    private boolean mInvalidateAllKeys;
    /** The keys that should be drawn */
    private final HashSet<Key> mInvalidatedKeys = new HashSet<>();
    /** The working rectangle for clipping */
    private final Rect mClipRect = new Rect();
    /** The keyboard bitmap buffer for faster updates */
    private Bitmap mOffscreenBuffer;
    /** Flag for whether the key hints should be displayed */
    private boolean mShowsHints;
    /** Scale for downscaling icons and fixed size backgrounds if keyboard height is set below 80% */
    private float mIconScaleFactor;
    /** The canvas for the above mutable keyboard bitmap */
    @NonNull
    private final Canvas mOffscreenCanvas = new Canvas();
    // Keyboard: the offscreen buffer of the software path (above) extended to the hardware path, for the main keyboard.
    // Set by MainKeyboardView. Source: HeliBoard's own KeyboardView.onDraw / mOffscreenBuffer, identical in LineageOS
    // https://github.com/LineageOS/android_packages_inputmethods_LatinIME/blob/HEAD/java/src/com/android/inputmethod/keyboard/KeyboardView.java
    protected boolean mDrawsRestImage = false;
    private static final String TAG = "RestImage"; // Keyboard: debug log tag of the rest image (adb logcat -s RestImage)
    /**
     * All keys of one Keyboard at rest, rendered by the GPU through a Picture (androidx LayerSnapshot / ink ImageDiffer
     * way), with what it was drawn for: the size, where the view lay in main_keyboard_frame (readGroundPlace), the
     * settings, and a signature per key (restSignature), so a later frame can tell whether it still shows the keys.
     * Same idea as the upstream buffer, kept while nothing it shows changed:
     * https://github.com/LineageOS/android_packages_inputmethods_LatinIME/blob/HEAD/java/src/com/android/inputmethod/keyboard/KeyboardView.java
     */
    private static final class RestImage {
        final Keyboard keyboard;
        final Bitmap bitmap;
        final float[] ground = new float[4];
        final Object settings;
        final HashMap<Key, Integer> signatures = new HashMap<>();
        RestImage(@NonNull final Keyboard keyboard, @NonNull final Bitmap bitmap, final Object settings) {
            this.keyboard = keyboard;
            this.bitmap = bitmap;
            this.settings = settings;
        }
    }
    /** The rest image of the keyboard shown, and the last ones of other keyboards (shift, symbols), at most MAX_CACHED_REST_IMAGES */
    private RestImage mRest;
    private final LinkedHashMap<Keyboard, RestImage> mRestCache = new LinkedHashMap<>();
    private static final int MAX_CACHED_REST_IMAGES = 3;
    /** Set by invalidateAllKeys and by a change of keyboard: the next frame compares the signature of every key */
    private boolean mCheckAllSignatures = true;
    /** True while the rest image is recorded: keys are drawn not pressed, not lit */
    private boolean mDrawingRestImage = false;
    /** Once createBitmap(Picture) failed, the view draws every key at every frame as before */
    private boolean mRestImageFailed = false;
    /** Keys drawn over the rest image in this frame */
    private final ArrayList<Key> mOverlayKeys = new ArrayList<>();
    /** The glass body of an overlay key, cut out of the rest image */
    private final Path mBodyPath = new Path();
    /** The sparkle ripple of a pressed key (Glass style, main keyboard); null when off. Its keys are drawn over the rest image. */
    @Nullable
    protected KeySparkle mKeySparkle;
    private final Path mSparklePath = new Path();
    private final float[] mGroundNow = new float[4];
    @NonNull
    private final Paint mPaint = new Paint();
    private final Paint.FontMetrics mFontMetrics = new Paint.FontMetrics();

    public KeyboardView(final Context context, final AttributeSet attrs) {
        this(context, attrs, R.attr.keyboardViewStyle);
    }

    public KeyboardView(final Context context, final AttributeSet attrs, final int defStyle) {
        super(context, attrs, defStyle);
        mColors = Settings.getValues().mColors;
        mIsRoundedStyle = mColors.getThemeStyle().equals(STYLE_ROUNDED) || mColors.getThemeStyle().equals(STYLE_GLASS);

        final TypedArray keyboardViewAttr = context.obtainStyledAttributes(attrs,
                R.styleable.KeyboardView, defStyle, R.style.KeyboardView);
        if (this instanceof MoreSuggestionsView)
            mKeyBackground = mColors.selectAndColorDrawable(keyboardViewAttr, ColorType.MORE_SUGGESTIONS_WORD_BACKGROUND);
        else if (this instanceof PopupKeysKeyboardView)
            mKeyBackground = mColors.selectAndColorDrawable(keyboardViewAttr, ColorType.POPUP_KEYS_BACKGROUND);
        else if (this instanceof EmojiPageKeyboardView && mColors.getThemeStyle().equals(STYLE_GLASS))
            mKeyBackground = GlassKeyDrawable.Companion.forEmoji(context, mColors); // Keyboard: the glyph alone, a glass circle when pressed
        else
            mKeyBackground = mColors.selectAndColorDrawable(keyboardViewAttr, ColorType.KEY_BACKGROUND);
        mKeyBackground.getPadding(mKeyBackgroundPadding);
        mFunctionalKeyBackground = mColors.selectAndColorDrawable(keyboardViewAttr, ColorType.FUNCTIONAL_KEY_BACKGROUND);
        mSpacebarBackground = mColors.selectAndColorDrawable(keyboardViewAttr, ColorType.SPACE_BAR_BACKGROUND);
        if (this instanceof PopupKeysKeyboardView)
            mActionKeyBackground = mColors.selectAndColorDrawable(keyboardViewAttr, ColorType.ACTION_KEY_POPUP_KEYS_BACKGROUND);
        else
            mActionKeyBackground = mColors.selectAndColorDrawable(keyboardViewAttr, ColorType.ACTION_KEY_BACKGROUND);

        mSpacebarIconWidthRatio = keyboardViewAttr.getFloat(
                R.styleable.KeyboardView_spacebarIconWidthRatio, 1.0f);
        mKeyHintLetterPadding = keyboardViewAttr.getDimension(
                R.styleable.KeyboardView_keyHintLetterPadding, 0.0f);
        mKeyPopupHintLetter = Settings.getValues().mShowsPopupHints
                ? keyboardViewAttr.getString(R.styleable.KeyboardView_keyPopupHintLetter)
                : "";
        mKeyPopupHintLetterPadding = keyboardViewAttr.getDimension(
                R.styleable.KeyboardView_keyPopupHintLetterPadding, 0.0f);
        mKeyShiftedLetterHintPadding = keyboardViewAttr.getDimension(
                R.styleable.KeyboardView_keyShiftedLetterHintPadding, 0.0f);
        mKeyTextShadowRadius = keyboardViewAttr.getFloat(
                R.styleable.KeyboardView_keyTextShadowRadius, KET_TEXT_SHADOW_RADIUS_DISABLED);
        mVerticalCorrection = keyboardViewAttr.getDimension(
                R.styleable.KeyboardView_verticalCorrection, 0.0f);
        keyboardViewAttr.recycle();

        final TypedArray keyAttr = context.obtainStyledAttributes(attrs,
                R.styleable.Keyboard_Key, defStyle, R.style.KeyboardView);
        mDefaultKeyLabelFlags = keyAttr.getInt(R.styleable.Keyboard_Key_keyLabelFlags, 0);
        mKeyVisualAttributes = KeyVisualAttributes.newInstance(keyAttr);
        keyAttr.recycle();

        mPaint.setAntiAlias(true);
        setFitsSystemWindows(true);
    }

    @Nullable
    public KeyVisualAttributes getKeyVisualAttribute() {
        return mKeyVisualAttributes;
    }

    private static void blendAlpha(@NonNull final Paint paint, final int alpha) {
        final int color = paint.getColor();
        paint.setARGB((paint.getAlpha() * alpha) / Constants.Color.ALPHA_OPAQUE,
                Color.red(color), Color.green(color), Color.blue(color));
    }

    public void setHardwareAcceleratedDrawingEnabled(final boolean enabled) {
        if (!enabled) return;
        // TODO: Should use LAYER_TYPE_SOFTWARE when hardware acceleration is off?
        setLayerType(LAYER_TYPE_HARDWARE, null);
    }

    /**
     * Attaches a keyboard to this view. The keyboard can be switched at any time and the
     * view will re-layout itself to accommodate the keyboard.
     * @see Keyboard
     * @see #getKeyboard()
     * @param keyboard the keyboard to display in this view
     */
    public void setKeyboard(@NonNull final Keyboard keyboard) {
        if (keyboard instanceof MoreSuggestions) {
            mColors.setBackground(this, ColorType.MORE_SUGGESTIONS_BACKGROUND);
        } else if (keyboard instanceof PopupKeysKeyboard) {
            mColors.setBackground(this, ColorType.POPUP_KEYS_BACKGROUND);
        } else {
            // actual background color/drawable is applied to main_keyboard_frame
            setBackgroundColor(Color.TRANSPARENT);
        }

        mKeyboard = keyboard;
        if (hasKeySparkle()) mKeySparkle.clear(); // Keyboard: the ripples belong to the keys of the old keyboard
        mKeyScaleForText = (float) Math.sqrt(1 / Settings.getValues().mKeyboardHeightScale);
        int scale = Math.min(2 * keyboard.mMostCommonKeyWidth, keyboard.mMostCommonKeyHeight - keyboard.mVerticalGap);
        int scaledKeySize = (int) (scale * mKeyScaleForText);
        mKeyDrawParams.updateParams(scaledKeySize, mKeyVisualAttributes);
        mKeyDrawParams.updateParams(scaledKeySize, keyboard.mKeyVisualAttributes);
        invalidateAllKeys();
        requestLayout();
        mFontSizeMultiplier = mKeyboard.mId.getElement().isEmojiLayout()
                // In the case of EmojiKeyFit, the size of emojis is taken care of by the size of the keys
                ? (Settings.getValues().mEmojiKeyFit ? 1 : Settings.getValues().mFontSizeMultiplierEmoji)
                : Settings.getValues().mFontSizeMultiplier;
        mHintFontSizeMultiplier = Settings.getValues().mHintFontSizeMultiplier;
    }

    /**
     * Returns the current keyboard being displayed by this view.
     * @return the currently attached keyboard
     * @see #setKeyboard(Keyboard)
     */
    @Nullable
    public Keyboard getKeyboard() {
        return mKeyboard;
    }

    protected float getVerticalCorrection() {
        return mVerticalCorrection;
    }

    @NonNull
    protected KeyDrawParams getKeyDrawParams() {
        return mKeyDrawParams;
    }

    protected void updateKeyDrawParams(final int keyHeight) {
        mKeyDrawParams.updateParams(keyHeight, mKeyVisualAttributes);
    }

    @Override
    protected void onMeasure(final int widthMeasureSpec, final int heightMeasureSpec) {
        final Keyboard keyboard = getKeyboard();
        if (keyboard == null) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
            return;
        }
        // The main keyboard expands to the entire this {@link KeyboardView}.
        final int width = keyboard.mOccupiedWidth + getPaddingLeft() + getPaddingRight();
        final int height = keyboard.mOccupiedHeight + getPaddingTop() + getPaddingBottom();
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onDraw(@NonNull final Canvas canvas) {
        super.onDraw(canvas);
        if (canvas.isHardwareAccelerated()) {
            if (mDrawsRestImage && !mRestImageFailed && onDrawWithRestImage(canvas)) return; // Keyboard: rest image
            onDrawKeyboard(canvas);
            return;
        }

        final boolean bufferNeedsUpdates = mInvalidateAllKeys || !mInvalidatedKeys.isEmpty();
        if (bufferNeedsUpdates || mOffscreenBuffer == null) {
            if (maybeAllocateOffscreenBuffer()) {
                mInvalidateAllKeys = true;
                // TODO: Stop using the offscreen canvas even when in software rendering
                mOffscreenCanvas.setBitmap(mOffscreenBuffer);
            }
            onDrawKeyboard(mOffscreenCanvas);
        }
        canvas.drawBitmap(mOffscreenBuffer, 0.0f, 0.0f, null);
    }

    /**
     * Keyboard: one frame of the hardware path with the rest image. The keys at rest are drawn once into a Picture and
     * turned into a bitmap by the GPU (Bitmap.createBitmap(Picture), so the glass shader works); each frame draws that
     * bitmap, then only the keys that show a pressed state (pressed, locked) or a light (KeyLight) over it, as
     * the offscreen buffer of upstream redraws only the invalidated keys. Returns false when the frame must be
     * drawn the old way (no keyboard, no size, createBitmap(Picture) failed).
     * Sources: HeliBoard / LineageOS KeyboardView.onDraw and mOffscreenBuffer
     * https://github.com/LineageOS/android_packages_inputmethods_LatinIME/blob/HEAD/java/src/com/android/inputmethod/keyboard/KeyboardView.java ;
     * Picture to bitmap as Compose's snapshot of a layer
     * https://github.com/androidx/androidx/blob/androidx-main/compose/ui/ui-graphics/src/androidMain/kotlin/androidx/compose/ui/graphics/layer/LayerSnapshot.android.kt
     * and https://developer.android.com/reference/android/graphics/Bitmap#createBitmap(android.graphics.Picture)
     */
    private boolean onDrawWithRestImage(@NonNull final Canvas canvas) {
        final Keyboard keyboard = getKeyboard();
        final int width = getWidth();
        final int height = getHeight();
        if (keyboard == null || width == 0 || height == 0) return false;
        updateDrawSettings();

        // Which keys show more than the rest image: pressed or locked now, or lit by the easter egg.
        mOverlayKeys.clear();
        for (final Key key : keyboard.getSortedKeys()) {
            if (key.isSpacer()) continue;
            if (key.isPressed() || key.isLocked() || litOf(key) > 0f || drawsOverRestImage(key)
                    || (hasKeySparkle() && mKeySparkle.isRunning(key))) mOverlayKeys.add(key);
        }

        // The image is kept while what it was drawn for still holds: the keyboard, the size, the settings, where the view
        // lies in the keyboard frame (the glass bends the ground behind it) and each key's signature. A press, a release
        // or an invalidateKey/invalidateAllKeys call alone never rebuilds it; the signature of a key that changed does.
        RestImage rest = restImageFor(keyboard);
        final String reason = rest == null ? "no image for this keyboard" : staleReason(rest, keyboard, width, height);
        if (reason != null) {
            if (BuildConfig.DEBUG) Log.d(TAG, "rest image rebuilt: " + reason);
            rest = buildRestImage(keyboard, width, height);
            if (rest == null) {
                mRestImageFailed = true;
                freeOffscreenBuffer();
                return false;
            }
            mRest = rest;
        }
        mCheckAllSignatures = false;
        final Bitmap restBitmap = rest.bitmap;

        if (mOverlayKeys.isEmpty()) {
            canvas.drawBitmap(restBitmap, 0f, 0f, null);
        } else {
            // The pressed key is drawn whole over the image: its place in the image is cut out so that a
            // translucent key background is not drawn twice. A glass key cuts only its body's rounded rect (the
            // ground around stays the image's); any other background cuts its rectangle.
            canvas.save();
            for (final Key key : mOverlayKeys) {
                final int x = key.getDrawX() + getPaddingLeft() - mKeyBackgroundPadding.left;
                final int y = key.getY() + getPaddingTop() - mKeyBackgroundPadding.top;
                final int w = key.getDrawWidth() + mKeyBackgroundPadding.left + mKeyBackgroundPadding.right;
                final int h = key.getHeight() + mKeyBackgroundPadding.top + mKeyBackgroundPadding.bottom;
                final Drawable background = key.isSpacer() ? null : key.selectBackgroundDrawable(
                        mKeyBackground, mFunctionalKeyBackground, mSpacebarBackground, mActionKeyBackground);
                if (background instanceof GlassKeyDrawable) {
                    background.setBounds(0, 0, w, h); // as onDrawKeyBackground, a glass key always fills its key
                    if (((GlassKeyDrawable) background).bodyPath(mBodyPath)) {
                        mBodyPath.offset(x, y);
                        canvas.clipOutPath(mBodyPath);
                        continue;
                    }
                }
                mClipRect.set(x, y, x + w, y + h);
                canvas.clipOutRect(mClipRect);
            }
            canvas.drawBitmap(restBitmap, 0f, 0f, null);
            canvas.restore();
            for (final Key key : mOverlayKeys) {
                onDrawKey(key, canvas, mPaint);
            }
        }

        mInvalidatedKeys.clear();
        mInvalidateAllKeys = false;
        return true;
    }

    /**
     * Keyboard: records every key at rest into a Picture and renders it into a RestImage, with the signatures it shows.
     * Null if the platform refuses. The image replaced is freed.
     * Source: Bitmap.createBitmap(Picture), https://developer.android.com/reference/android/graphics/Bitmap#createBitmap(android.graphics.Picture) ;
     * Picture recording as in androidx ink's ImageDiffer and Compose's LayerSnapshot (see onDrawWithRestImage)
     */
    @Nullable
    private RestImage buildRestImage(@NonNull final Keyboard keyboard, final int width, final int height) {
        final Picture picture = new Picture();
        final Canvas recorder = picture.beginRecording(width, height);
        mDrawingRestImage = true;
        try {
            for (final Key key : keyboard.getSortedKeys()) {
                onDrawKey(key, recorder, mPaint);
            }
        } catch (Throwable t) {
            return null;
        } finally {
            mDrawingRestImage = false;
            picture.endRecording();
        }
        try {
            final RestImage image = new RestImage(keyboard, Bitmap.createBitmap(picture), Settings.getValues());
            readGroundPlace(image.ground);
            for (final Key key : keyboard.getSortedKeys()) image.signatures.put(key, restSignature(key));
            if (mRest != null && mRest.keyboard == keyboard) mRest.bitmap.recycle();
            return image;
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * Keyboard: the rest image of this keyboard: the one shown, else one kept from the last times it was shown (the shifted
     * and the symbols keyboards come back at each shift or ?123), else null. The image of the keyboard left is kept,
     * the oldest beyond MAX_CACHED_REST_IMAGES freed. Source: LinkedHashMap, the same least-recent-first cache as
     * https://developer.android.com/reference/android/util/LruCache
     */
    @Nullable
    private RestImage restImageFor(@NonNull final Keyboard keyboard) {
        if (mRest != null && mRest.keyboard == keyboard) return mRest;
        if (mRest != null) {
            mRestCache.put(mRest.keyboard, mRest);
            while (mRestCache.size() > MAX_CACHED_REST_IMAGES) {
                final Keyboard eldest = mRestCache.keySet().iterator().next();
                mRestCache.remove(eldest).bitmap.recycle();
            }
        }
        mRest = mRestCache.remove(keyboard);
        mCheckAllSignatures = true; // an image kept from before: all its keys are compared
        return mRest;
    }

    /** Keyboard: why the image no longer shows the keyboard, null if it still does (it is then drawn as is) */
    @Nullable
    private String staleReason(@NonNull final RestImage rest, @NonNull final Keyboard keyboard, final int width, final int height) {
        if (rest.bitmap.getWidth() != width || rest.bitmap.getHeight() != height) return "size";
        if (rest.settings != Settings.getValues()) return "settings";
        readGroundPlace(mGroundNow);
        if (!Arrays.equals(mGroundNow, rest.ground)) return "view moved in the frame";
        if (mCheckAllSignatures) {
            for (final Key key : keyboard.getSortedKeys()) {
                if (!sameSignature(rest, key)) return "signature of key " + key.getCode() + " (all keys compared)";
            }
        } else {
            for (final Key key : mInvalidatedKeys) {
                if (keyboard.hasKey(key) && !sameSignature(rest, key)) return "signature of key " + key.getCode();
            }
        }
        return null;
    }

    private boolean sameSignature(@NonNull final RestImage rest, @NonNull final Key key) {
        final Integer drawn = rest.signatures.get(key);
        return drawn != null && drawn == restSignature(key);
    }

    /**
     * Keyboard: what the rest image shows of a key that can change without a new Keyboard: the label, hint and icon
     * names are final in Key, so only its enabled state (the mic, the hint icon), its background type, and what a subclass
     * adds (restSignatureOf). A press, a release or a lock is not in it: those keys are drawn over the image.
     * Source: HeliBoard's Key (mEnabled, the only drawn state it changes, Key.getIcon) ;
     * https://github.com/HeliBorg/HeliBoard/blob/main/app/src/main/java/helium314/keyboard/keyboard/Key.java
     */
    private int restSignature(@NonNull final Key key) {
        return 31 * ((key.isEnabled() ? 1 : 0) + 2 * key.getBackgroundType()) + restSignatureOf(key);
    }

    /** Keyboard: what a subclass draws on a key besides the key (the language on the space bar); 0 here */
    protected int restSignatureOf(@NonNull final Key key) {
        return 0;
    }

    /** Keyboard: a key a subclass draws over the rest image although no finger is on it (the space bar while its language fades) */
    protected boolean drawsOverRestImage(@NonNull final Key key) {
        return false;
    }

    /** Keyboard: true while the rest image is being drawn (a subclass then draws its settled look, not an animation frame) */
    protected final boolean isDrawingRestImage() {
        return mDrawingRestImage;
    }

    /**
     * Keyboard: where this view lies in main_keyboard_frame (left, top, then the frame's width and height), the walk
     * GlassKeyDrawable.place makes to place the ground behind a glass key (left + translationX, top + translationY of each
     * parent up to the frame); without a frame, 0, 0 and this view's size. Source: View.getLeft / getTranslationX,
     * https://developer.android.com/reference/android/view/View#getLeft()
     */
    private void readGroundPlace(@NonNull final float[] out) {
        float dx = 0f;
        float dy = 0f;
        View v = this;
        while (v != null && v.getId() != R.id.main_keyboard_frame) {
            dx += v.getLeft() + v.getTranslationX();
            dy += v.getTop() + v.getTranslationY();
            v = v.getParent() instanceof View ? (View) v.getParent() : null;
        }
        out[0] = v == null ? 0f : dx;
        out[1] = v == null ? 0f : dy;
        out[2] = v == null ? getWidth() : v.getWidth();
        out[3] = v == null ? getHeight() : v.getHeight();
    }

    /**
     * Keyboard: turns on the sparkle ripple of a pressed key, for the Glass style on Android 13 and later (RuntimeShader).
     * Each frame of a ripple invalidates its key. Source: SparklePress (Modules), whose node draws AOSP's RippleShader,
     * https://github.com/aosp-mirror/platform_frameworks_base/blob/main/graphics/java/android/graphics/drawable/RippleShader.java ;
     * View.invalidate(l, t, r, b), https://developer.android.com/reference/android/view/View#invalidate(int,%20int,%20int,%20int)
     */
    protected final void enableKeySparkle() {
        // point 54: the ripple is a setting, off by default (read at each view's creation, a theme reload rebuilds the view)
        final boolean wanted = KtxKt.prefs(getContext()).getBoolean(Settings.PREF_KEY_SPARKLE, Defaults.PREF_KEY_SPARKLE);
        if (!wanted || !mColors.getThemeStyle().equals(STYLE_GLASS) || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return;
        mKeySparkle = KeySparkle.forColors(getContext(), mColors, key -> {
            final int x = key.getX() + getPaddingLeft();
            final int y = key.getY() + getPaddingTop();
            invalidate(x, y, x + key.getWidth(), y + key.getHeight());
        });
    }

    // Keyboard: mKeySparkle exists only from API 33, https://developer.android.com/reference/androidx/annotation/ChecksSdkIntAtLeast
    @ChecksSdkIntAtLeast(api = Build.VERSION_CODES.TIRAMISU)
    protected final boolean hasKeySparkle() {
        return mKeySparkle != null;
    }

    /**
     * Keyboard: the ripple of a key, between its background and its label, clipped to the body of its glass key. Only on a
     * glass key; the background's bounds are set by onDrawKeyBackground, the canvas is at the key's top left.
     * Source: SparklePressNode.draw (the ripple drawn behind the content, clipped to the shape), AOSP's RippleDrawable
     * https://github.com/aosp-mirror/platform_frameworks_base/blob/main/graphics/java/android/graphics/drawable/RippleDrawable.java
     */
    private void drawKeySparkle(@NonNull final Key key, @NonNull final Canvas canvas, @NonNull final Drawable background) {
        if (!hasKeySparkle() || mDrawingRestImage || !(background instanceof GlassKeyDrawable)
                || !((GlassKeyDrawable) background).bodyPath(mSparklePath)) return;
        canvas.translate(-mKeyBackgroundPadding.left, -mKeyBackgroundPadding.top); // where onDrawKeyBackground draws it
        mKeySparkle.draw(canvas, key, mSparklePath, background.getBounds().width(), background.getBounds().height(),
                mKeyBackgroundPadding.left, mKeyBackgroundPadding.top);
        canvas.translate(mKeyBackgroundPadding.left, mKeyBackgroundPadding.top);
    }

    /** Keyboard: how much the easter egg's light glows on this key now, 0 when none runs (the value onDrawKeyBackground uses) */
    private float litOf(@NonNull final Key key) {
        return mKeyLight == null ? 0f : mKeyLight.litAt(key.getDrawX() + key.getDrawWidth() / 2f);
    }

    /** Keyboard: the egg's frame: the rest image stays, the lit keys are drawn over it again (see onDrawWithRestImage) */
    private void invalidateForLight() {
        if (mDrawsRestImage && mRest != null && isHardwareAccelerated()) invalidate();
        else invalidateAllKeys();
    }

    private boolean maybeAllocateOffscreenBuffer() {
        final int width = getWidth();
        final int height = getHeight();
        if (width == 0 || height == 0) {
            return false;
        }
        if (mOffscreenBuffer != null && mOffscreenBuffer.getWidth() == width
                && mOffscreenBuffer.getHeight() == height) {
            return false;
        }
        freeOffscreenBuffer();
        mOffscreenBuffer = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        return true;
    }

    private void freeOffscreenBuffer() {
        // Keyboard: the rest images go with the buffer
        if (mRest != null) mRest.bitmap.recycle();
        mRest = null;
        for (final RestImage image : mRestCache.values()) image.bitmap.recycle();
        mRestCache.clear();
        mCheckAllSignatures = true;
        mOffscreenCanvas.setBitmap(null);
        mOffscreenCanvas.setMatrix(null);
        if (mOffscreenBuffer != null) {
            mOffscreenBuffer.recycle();
            mOffscreenBuffer = null;
        }
    }

    // Keyboard: the first lines of onDrawKeyboard (upstream's, unchanged), shared with onDrawWithRestImage
    // https://github.com/HeliBorg/HeliBoard/blob/main/app/src/main/java/helium314/keyboard/keyboard/KeyboardView.java
    private void updateDrawSettings() {
        mShowsHints = Settings.getValues().mShowsHints;
        final float scale = Settings.getValues().mKeyboardHeightScale;
        mIconScaleFactor = scale < 0.8f ? scale + 0.2f : 1f;
    }

    private void onDrawKeyboard(@NonNull final Canvas canvas) {
        final Keyboard keyboard = getKeyboard();
        if (keyboard == null) {
            return;
        }

        updateDrawSettings();
        final Paint paint = mPaint;
        final Drawable background = getBackground();
        // Calculate clip region and set.
        final boolean drawAllKeys = mInvalidateAllKeys || mInvalidatedKeys.isEmpty();
        final boolean isHardwareAccelerated = canvas.isHardwareAccelerated();
        // TODO: Confirm if it's really required to draw all keys when hardware acceleration is on.
        if (drawAllKeys || isHardwareAccelerated) {
            if (!isHardwareAccelerated && background != null) {
                // Need to draw keyboard background on {@link #mOffscreenBuffer}.
                canvas.drawColor(Color.BLACK, PorterDuff.Mode.CLEAR);
                background.draw(canvas);
            }
            // Draw all keys.
            for (final Key key : keyboard.getSortedKeys()) {
                onDrawKey(key, canvas, paint);
            }
        } else {
            for (final Key key : mInvalidatedKeys) {
                if (!keyboard.hasKey(key)) {
                    continue;
                }
                if (background != null) {
                    // Need to redraw key's background on {@link #mOffscreenBuffer}.
                    final int x = key.getX() + getPaddingLeft();
                    final int y = key.getY() + getPaddingTop();
                    mClipRect.set(x, y, x + key.getWidth(), y + key.getHeight());
                    canvas.save();
                    canvas.clipRect(mClipRect);
                    canvas.drawColor(Color.BLACK, PorterDuff.Mode.CLEAR);
                    background.draw(canvas);
                    canvas.restore();
                }
                onDrawKey(key, canvas, paint);
            }
        }

        mInvalidatedKeys.clear();
        mInvalidateAllKeys = false;
    }

    private void onDrawKey(@NonNull final Key key, @NonNull final Canvas canvas,
            @NonNull final Paint paint) {
        final int keyDrawX = key.getDrawX() + getPaddingLeft();
        final int keyDrawY = key.getY() + getPaddingTop();
        canvas.translate(keyDrawX, keyDrawY);

        final KeyVisualAttributes attr = key.getVisualAttributes();
        // don't use the raw key height, linear font scaling with height is too extreme
        final KeyDrawParams params = mKeyDrawParams.mayCloneAndUpdateParams((int) (key.getHeight() * mKeyScaleForText), attr);
        params.mAnimAlpha = Constants.Color.ALPHA_OPAQUE;

        if (!key.isSpacer()) {
            final Drawable background = key.selectBackgroundDrawable(
                    mKeyBackground, mFunctionalKeyBackground, mSpacebarBackground, mActionKeyBackground);
            // Keyboard: the rest image shows every key released (Key.selectBackgroundDrawable's own state table)
            if (mDrawingRestImage)
                background.setState(Key.KeyBackgroundState.STATES[key.getBackgroundType()].getState(false));
            onDrawKeyBackground(key, canvas, background);
            if (hasKeySparkle() && mKeySparkle.isRunning(key)) drawKeySparkle(key, canvas, background);
        }
        onDrawKeyTopVisuals(key, canvas, paint, params);

        canvas.translate(-keyDrawX, -keyDrawY);
    }

    // Draw key background.
    protected void onDrawKeyBackground(@NonNull final Key key, @NonNull final Canvas canvas,
            @NonNull final Drawable background) {
        final int keyWidth = key.getDrawWidth();
        final int keyHeight = key.getHeight();
        final int bgWidth, bgHeight, bgX, bgY;
        if (key.needsToKeepBackgroundAspectRatio(mDefaultKeyLabelFlags)
                // HACK: To disable expanding normal/functional key background.
                && !key.hasCustomActionLabel()
                && !(background instanceof GlassKeyDrawable) // Keyboard: a glass key fills its key
                && !(background instanceof GlassCalloutItemDrawable)) {
            bgWidth = (int) (background.getIntrinsicWidth() * mIconScaleFactor);
            bgHeight = (int) (background.getIntrinsicHeight() * mIconScaleFactor);
            bgX = (keyWidth - bgWidth) / 2;
            bgY = (keyHeight - bgHeight) / 2;
        } else {
            final Rect padding = mKeyBackgroundPadding;
            bgWidth = keyWidth + padding.left + padding.right;
            bgHeight = keyHeight + padding.top + padding.bottom;
            bgY = -padding.top;
            bgX = -padding.left;
        }
        background.setBounds(0, 0, bgWidth, bgHeight);
        if (background instanceof GlassKeyDrawable) { // Keyboard: the glass bends the ground behind the key
            ((GlassKeyDrawable) background).place(this, key.getDrawX() + getPaddingLeft() + bgX, key.getY() + getPaddingTop() + bgY);
            // easter eggs 4 and 5: the light of this key at this frame (KeyLight), 0 when none runs
            if (mKeyLight != null && !mDrawingRestImage) // the rest image is drawn without light
                ((GlassKeyDrawable) background).setLit(litOf(key));
        }
        canvas.translate(bgX, bgY);
        background.draw(canvas);
        canvas.translate(-bgX, -bgY);
        if (background instanceof GlassKeyDrawable) {
            ((GlassKeyDrawable) background).setLit(0f);
        }
    }

    /**
     * Keyboard: easter eggs 4 and 5. Lights the keys, a wave from left to right or all together (KeyLight); the light
     * is redrawn at each frame of a ValueAnimator by {@link #invalidateAllKeys}, and nothing runs afterwards.
     * Source: ValueAnimator, https://developer.android.com/reference/android/animation/ValueAnimator
     */
    public void playKeyLight(@NonNull final KeyLight.Mode mode) {
        if (mKeyLight == null) mKeyLight = new KeyLight(() -> { invalidateForLight(); return kotlin.Unit.INSTANCE; });
        mKeyLight.start(mode, getWidth());
    }

    /** Ends the light of easter eggs 4 and 5 at once. Source: Animator.cancel, https://developer.android.com/reference/android/animation/Animator#cancel() */
    public void stopKeyLight() {
        if (mKeyLight != null) mKeyLight.cancel();
    }

    // Draw key top visuals.
    protected void onDrawKeyTopVisuals(@NonNull final Key key, @NonNull final Canvas canvas,
            @NonNull final Paint paint, @NonNull final KeyDrawParams params) {
        final int keyWidth = key.getDrawWidth();
        final int keyHeight = key.getHeight();
        final float centerX = keyWidth * 0.5f;
        final float centerY = keyHeight * 0.5f;

        // Draw key label.
        final Keyboard keyboard = getKeyboard();
        final Drawable icon = (keyboard == null) ? null
                : key.getIcon(keyboard.mIconsSet, params.mAnimAlpha);
        float labelX = centerX;
        float labelBaseline = centerY;
        final String label = key.getLabel();
        if (label != null) {
            paint.setTypeface(KeyboardTypeface.resolve(label, key.selectTypeface(params)));
            paint.setTextSize(key.selectTextSize(params) * mFontSizeMultiplier);
            if (this instanceof PopupKeysKeyboardView && ((PopupKeysKeyboardView) this).isActionCallout()) // Keyboard: ActionCallout's item font, title3 (20)
                paint.setTextSize(android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP,
                        GlassCalloutItemDrawable.TEXT_SIZE_SP, getResources().getDisplayMetrics()));
            final float labelCharHeight = TypefaceUtils.getReferenceCharHeight(paint);
            final float labelCharWidth = TypefaceUtils.getReferenceCharWidth(paint);

            // Vertical label text alignment.
            labelBaseline = centerY + labelCharHeight / 2.0f;

            // Horizontal label text alignment
            if (key.isAlignLabelOffCenter() && mShowsHints) {
                // The label is placed off center of the key. Currently used only on "phone number" layout
                // to have letter hints shown nicely. We don't want to align it off center if hints are off.
                // use a non-negative number to avoid label starting left of the letter for high keyboard scale on holo phone layout
                labelX = Math.max(0f, centerX + params.mLabelOffCenterRatio * labelCharWidth);
                paint.setTextAlign(Align.LEFT);
            } else {
                labelX = centerX;
                paint.setTextAlign(Align.CENTER);
            }
            if (key.needsAutoXScale()) {
                final int width;
                if (key.needsToKeepBackgroundAspectRatio(mDefaultKeyLabelFlags)) {
                    // make sure the text stays inside bounds of background drawable
                    Drawable bg = key.selectBackgroundDrawable(mKeyBackground, mFunctionalKeyBackground, mSpacebarBackground, mActionKeyBackground);
                    width = Math.min(bg.getBounds().bottom, bg.getBounds().right);
                } else width = keyWidth;
                final float ratio = Math.min(1.0f, (width * MAX_LABEL_RATIO) / TypefaceUtils.getStringWidth(label, paint));
                // Keyboard: on the emoji page every sign shrinks whole (HeliBoard's needsAutoScale branch), never narrowed
                // by setTextScaleX: ﷽ ﷲ ﷺ ﷻ ﷴ ۞ ۩ ۝ keep their proportions
                if (key.needsAutoScale() || this instanceof EmojiPageKeyboardView
                        || (keyboard != null && keyboard.mId.getElement().isEmojiLayout())) {
                    final float autoSize = paint.getTextSize() * ratio;
                    paint.setTextSize(autoSize);
                } else {
                    paint.setTextScaleX(ratio);
                }
            }

            if (key.isEnabled()) {
                if (StringUtilsKt.isEmoji(label))
                    paint.setColor(key.selectTextColor(params) | 0xFF000000); // ignore alpha for emojis (though actually color isn't applied anyway and we could just set white)
                else if (this instanceof PopupKeysKeyboardView && ((PopupKeysKeyboardView) this).isActionCallout())
                    paint.setColor(((PopupKeysKeyboardView) this).calloutTextColor(key)); // Keyboard: plain labels, the selected one on its pill
                else if (key.hasActionKeyBackground())
                    paint.setColor(mColors.get(ColorType.ACTION_KEY_ICON));
                else if (this instanceof EmojiPageKeyboardView)
                    paint.setColor(mColors.get(ColorType.EMOJI_KEY_TEXT));
                else if (this instanceof PopupKeysKeyboardView)
                    paint.setColor(mColors.get(ColorType.POPUP_KEY_TEXT));
                else
                    paint.setColor(key.selectTextColor(params));
                // Set a drop shadow for the text if the shadow radius is positive value.
                if (mKeyTextShadowRadius > 0.0f) {
                    paint.setShadowLayer(mKeyTextShadowRadius, 0.0f, 0.0f, params.mTextShadowColor);
                } else {
                    paint.clearShadowLayer();
                }
            } else {
                // Make label invisible
                paint.setColor(Color.TRANSPARENT);
                paint.clearShadowLayer();
            }
            blendAlpha(paint, params.mAnimAlpha);
            canvas.drawText(label, 0, label.length(), labelX, labelBaseline, paint);
            // Turn off drop shadow and reset x-scale.
            paint.clearShadowLayer();
            paint.setTextScaleX(1.0f);
        }

        // Draw hint label.
        String hintLabel = key.getHintLabel();
        Drawable hintIcon = (keyboard == null || !mShowsHints || hintLabel != null) ? null
                        : key.getHintIcon(keyboard.mIconsSet, params.mAnimAlpha);
        if (hintLabel != null && mShowsHints) {
            paint.setTextSize(key.selectHintTextSize(params) * mHintFontSizeMultiplier);
            paint.setColor(key.selectHintTextColor(params));
            // TODO: Should add a way to specify type face for hint letters
            paint.setTypeface(KeyboardTypeface.resolve(hintLabel, Typeface.DEFAULT_BOLD));
            blendAlpha(paint, params.mAnimAlpha);
            final float labelCharHeight = TypefaceUtils.getReferenceCharHeight(paint);
            final float labelCharWidth = TypefaceUtils.getReferenceCharWidth(paint);
            final boolean isFunctionalKeyAndRoundedStyle = mIsRoundedStyle && key.hasFunctionalBackground();
            final float hintX, hintBaseline;
            if (key.hasHintLabel()) {
                // The hint label is placed just right of the key label. Used mainly on
                // "phone number" layout.
                hintX = labelX + params.mHintLabelOffCenterRatio * labelCharWidth;
                if (key.isAlignHintLabelToBottom(mDefaultKeyLabelFlags)) {
                    hintBaseline = labelBaseline;
                } else {
                    hintBaseline = centerY + labelCharHeight / 2.0f;
                }
                paint.setTextAlign(Align.LEFT);
                // shrink hint label before it's off the key
                // looks bad, but still better than the alternative
                final float ratio = Math.min(1.0f, (keyWidth - hintX) * 0.95f / TypefaceUtils.getStringWidth(hintLabel, paint));
                final float autoSize = paint.getTextSize() * ratio;
                paint.setTextSize(autoSize);
            } else if (key.hasShiftedLetterHint()) {
                // The hint label is placed at top-right corner of the key. Used mainly on tablet.
                hintX = keyWidth - mKeyShiftedLetterHintPadding - labelCharWidth / 2.0f;
                paint.getFontMetrics(mFontMetrics);
                hintBaseline = -mFontMetrics.top;
                paint.setTextAlign(Align.CENTER);
            } else { // key.hasHintLetter()
                // The hint letter is placed at top-right corner of the key. Used mainly on phone.
                final float hintDigitWidth = TypefaceUtils.getReferenceDigitWidth(paint);
                final float hintLabelWidth = TypefaceUtils.getStringWidth(hintLabel, paint);
                hintBaseline = -paint.ascent();
                hintX = isFunctionalKeyAndRoundedStyle
                        ? keyWidth - hintBaseline
                        : keyWidth - mKeyHintLetterPadding - Math.max(hintDigitWidth, hintLabelWidth) / 2.0f;
                paint.setTextAlign(Align.CENTER);
            }
            final float adjustmentY = isFunctionalKeyAndRoundedStyle
                    ? hintBaseline * 0.5f
                    : params.mHintLabelVerticalAdjustment * labelCharHeight;
            canvas.drawText(hintLabel, 0, hintLabel.length(), hintX, hintBaseline + adjustmentY, paint);
        } else if (hintIcon != null) {
            int iconSize = (int) (key.selectHintTextSize(params) * mHintFontSizeMultiplier);
            boolean isFunctionalKeyAndRoundedStyle = mIsRoundedStyle && (key.hasFunctionalBackground() || key.hasActionKeyBackground());
            float hintX, hintBaseline;
            if (key.hasHintLabel()) {
                // The hint icon is placed just right of the key label. Used mainly on "phone number" layout.
                hintX = labelX + params.mHintLabelOffCenterRatio * iconSize;
                hintBaseline = centerY + iconSize / 2.0f;
            } else if (key.hasShiftedLetterHintIcon()) {
                // The hint label is placed at top-right corner of the key. Used mainly on tablet.
                hintX = keyWidth - mKeyShiftedLetterHintPadding - iconSize / 2.0f;
                paint.getFontMetrics(mFontMetrics);
                hintBaseline = -mFontMetrics.top;
            } else { // key.hasHintLetter()
                // The hint letter is placed at top-right corner of the key. Used mainly on phone.
                hintBaseline = 0;
                hintX = isFunctionalKeyAndRoundedStyle
                        ? keyWidth - iconSize * 1.5f
                        : keyWidth - mKeyHintLetterPadding - iconSize;
            }
            float adjustmentY = isFunctionalKeyAndRoundedStyle
                                      ? iconSize * 0.5f
                                      : params.mHintLabelVerticalAdjustment * iconSize;
            hintIcon.setColorFilter(key.selectHintTextColor(params), PorterDuff.Mode.MULTIPLY);
            drawIcon(canvas, hintIcon, (int)hintX, (int)(hintBaseline + adjustmentY), iconSize, iconSize);
        } else if (key.getPopupKeys() != null && ! key.hasNoPanelAutoPopupKey()
                        && (key.hasActionKeyBackground() || key.getBackgroundType() == Key.BACKGROUND_TYPE_FUNCTIONAL)) {
            drawKeyPopupHint(key, canvas, paint, params);
        }

        // Draw key icon.
        if (label == null && icon != null) {
            int iconWidth = key.getCode() == Constants.CODE_SPACE && icon instanceof NinePatchDrawable
                ? (int) (keyWidth * mSpacebarIconWidthRatio * mIconScaleFactor)
                : (int) (Math.min(icon.getIntrinsicWidth(), keyWidth) * mIconScaleFactor);
            int iconHeight = (int) (icon.getIntrinsicHeight() * mIconScaleFactor);
            int iconY = key.isAlignIconToBottom()
                ? keyHeight - iconHeight
                : (keyHeight - iconHeight) / 2; // Align vertically center.
            int iconX = (keyWidth - iconWidth) / 2; // Align horizontally center.
            setKeyIconColor(key, icon, keyboard);
            drawIcon(canvas, icon, iconX, iconY, iconWidth, iconHeight);
        }
    }

    // Draw popup hint "..." at the center or bottom right corner of the key, depending on style.
    protected void drawKeyPopupHint(@NonNull final Key key, @NonNull final Canvas canvas,
            @NonNull final Paint paint, @NonNull final KeyDrawParams params) {
        if (TextUtils.isEmpty(mKeyPopupHintLetter)) {
            return;
        }
        final int keyWidth = key.getDrawWidth();
        final int keyHeight = key.getHeight();
        final float labelCharWidth = TypefaceUtils.getReferenceCharWidth(paint);
        final float hintX;
        final float hintBaseline = paint.ascent();
        paint.setTypeface(params.mTypeface);
        paint.setTextSize(params.mHintLetterSize);
        paint.setColor(params.mHintLabelColor);
        paint.setTextAlign(Align.CENTER);
        if (mIsRoundedStyle) {
            if (key.getBackgroundType() == Key.BACKGROUND_TYPE_SPACEBAR)
                hintX = keyWidth + hintBaseline + labelCharWidth * 0.1f;
            else
                hintX = key.hasFunctionalBackground() || key.hasActionKeyBackground() ? keyWidth / 2.0f : keyWidth - mKeyHintLetterPadding - labelCharWidth / 2.0f;
        } else {
            hintX = keyWidth - mKeyHintLetterPadding - TypefaceUtils.getReferenceCharWidth(paint) / 2.0f;
        }
        final float hintY = keyHeight - mKeyPopupHintLetterPadding;
        canvas.drawText(mKeyPopupHintLetter, hintX, hintY, paint);
    }

    protected static void drawIcon(@NonNull final Canvas canvas,@NonNull final Drawable icon,
            final int x, final int y, final int width, final int height) {
        canvas.translate(x, y);
        icon.setBounds(0, 0, width, height);
        icon.draw(canvas);
        canvas.translate(-x, -y);
    }

    public Paint newLabelPaint(@Nullable final Key key) {
        final Paint paint = new Paint();
        paint.setAntiAlias(true);
        if (key == null) {
            paint.setTypeface(mKeyDrawParams.mTypeface);
            paint.setTextSize(mKeyDrawParams.mLabelSize);
        } else {
            paint.setColor(key.selectTextColor(mKeyDrawParams));
            paint.setTypeface(key.selectTypeface(mKeyDrawParams));
            paint.setTextSize(key.selectTextSize(mKeyDrawParams) * mFontSizeMultiplier);
        }
        return paint;
    }

    /**
     * Requests a redraw of the entire keyboard. Calling {@link #invalidate} is not sufficient
     * because the keyboard renders the keys to an off-screen buffer and an invalidate() only
     * draws the cached buffer.
     * @see #invalidateKey(Key)
     */
    public void invalidateAllKeys() {
        mInvalidatedKeys.clear();
        mInvalidateAllKeys = true;
        mCheckAllSignatures = true; // Keyboard: the rest image is kept if every key still shows the same (onDrawWithRestImage)
        invalidate();
    }

    /**
     * Invalidates a key so that it will be redrawn on the next repaint. Use this method if only
     * one key is changing it's content. Any changes that affect the position or size of the key
     * may not be honored.
     * @param key key in the attached {@link Keyboard}.
     * @see #invalidateAllKeys
     */
    public void invalidateKey(@Nullable final Key key) {
        if (mInvalidateAllKeys || key == null) {
            return;
        }
        mInvalidatedKeys.add(key);
        final int x = key.getX() + getPaddingLeft();
        final int y = key.getY() + getPaddingTop();
        invalidate(x, y, x + key.getWidth(), y + key.getHeight());
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        stopKeyLight();
        if (hasKeySparkle()) mKeySparkle.clear(); // Keyboard: no ripple runs once the view is gone
        freeOffscreenBuffer();
    }

    public void deallocateMemory() {
        freeOffscreenBuffer();
    }

    private void setKeyIconColor(Key key, Drawable icon, Keyboard keyboard) {
        if (this instanceof PopupKeysKeyboardView && ((PopupKeysKeyboardView) this).isActionCallout()) {
            // Keyboard: an icon item as a label item (calloutTextColor)
            icon.setColorFilter(((PopupKeysKeyboardView) this).calloutTextColor(key), PorterDuff.Mode.SRC_IN);
        } else if (key.hasActionKeyBackground()) {
            mColors.setColor(icon, ColorType.ACTION_KEY_ICON);
        } else if (key.isShift() && keyboard != null) {
            if (keyboard.mId.getElement().isAlphabetShifted())
                mColors.setColor(icon, ColorType.SHIFT_KEY_ICON);
            else
                mColors.setColor(icon, ColorType.KEY_ICON); // normal key if not shifted
        } else if (key.getBackgroundType() != Key.BACKGROUND_TYPE_NORMAL) {
            mColors.setColor(icon, ColorType.KEY_ICON);
        } else if (this instanceof PopupKeysKeyboardView) {
            mColors.setColor(icon, ColorType.POPUP_KEY_ICON);
        } else if (key.getCode() == Constants.CODE_SPACE || key.getCode() == KeyCode.ZWNJ) {
            // set color of default number pad space bar icon for Holo style, or for zero-width non-joiner (zwnj) on some layouts like nepal
            mColors.setColor(icon, ColorType.KEY_ICON);
        } else {
            mColors.setColor(icon, ColorType.KEY_TEXT);
        }
    }

}
