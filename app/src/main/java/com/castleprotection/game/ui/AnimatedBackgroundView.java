package com.castleprotection.game.ui;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Movie;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

import com.castleprotection.game.R;

import java.io.IOException;
import java.io.InputStream;

/**
 * Full-screen background that shows either an animated GIF or a static image, center-cropped.
 *
 * XML usage (see res/layout/activity_main.xml, attrs in res/values/attrs.xml):
 *   app:imageSrc="@drawable/bg_battlefield"   any drawable: png / jpg / xml
 *   app:gifSrc="@raw/my_background"           optional, a .gif placed in res/raw/ (wins over imageSrc)
 *
 * GIF playback uses android.graphics.Movie, the only built-in GIF decoder available on API 21-27
 * (AnimatedImageDrawable arrived in API 28). It is deprecated in 28 but still works, and needs a
 * software layer.
 *
 * Reference: https://developer.android.com/reference/android/graphics/Movie
 *            https://developer.android.com/training/custom-views/create-view#customattr
 */
public class AnimatedBackgroundView extends View {

    private Movie movie;
    private long movieStart;
    private Drawable image;

    public AnimatedBackgroundView(Context context) {
        this(context, null);
    }

    public AnimatedBackgroundView(Context context, AttributeSet attrs) {
        super(context, attrs);
        TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.AnimatedBackgroundView);
        try {
            image = a.getDrawable(R.styleable.AnimatedBackgroundView_imageSrc);
            int gifRes = a.getResourceId(R.styleable.AnimatedBackgroundView_gifSrc, 0);
            if (gifRes != 0) setGifResource(gifRes);
        } finally {
            a.recycle();
        }
    }

    @SuppressWarnings("deprecation")
    public void setGifResource(int rawResId) {
        InputStream in = getResources().openRawResource(rawResId);
        try {
            movie = Movie.decodeStream(in);
        } finally {
            try {
                in.close();
            } catch (IOException ignored) {
            }
        }
        if (movie != null && movie.width() > 0 && movie.height() > 0) {
            setLayerType(LAYER_TYPE_SOFTWARE, null);
            movieStart = 0;
        } else {
            movie = null;
        }
        invalidate();
    }

    public void setImage(Drawable drawable) {
        image = drawable;
        movie = null;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (movie != null) {
            drawMovie(canvas);
        } else if (image != null) {
            drawImage(canvas);
        }
    }

    @SuppressWarnings("deprecation")
    private void drawMovie(Canvas canvas) {
        long now = SystemClock.uptimeMillis();
        if (movieStart == 0) movieStart = now;
        int duration = movie.duration() > 0 ? movie.duration() : 1000;
        movie.setTime((int) ((now - movieStart) % duration));

        float scale = Math.max(getWidth() / (float) movie.width(), getHeight() / (float) movie.height());
        canvas.save();
        canvas.translate((getWidth() - movie.width() * scale) / 2f, (getHeight() - movie.height() * scale) / 2f);
        canvas.scale(scale, scale);
        movie.draw(canvas, 0, 0);
        canvas.restore();

        postInvalidateOnAnimation();   // next frame
    }

    private void drawImage(Canvas canvas) {
        int iw = image.getIntrinsicWidth();
        int ih = image.getIntrinsicHeight();
        if (iw <= 0 || ih <= 0) {
            // shapes / gradients have no intrinsic size: just stretch
            image.setBounds(0, 0, getWidth(), getHeight());
        } else {
            float scale = Math.max(getWidth() / (float) iw, getHeight() / (float) ih);
            int w = Math.round(iw * scale);
            int h = Math.round(ih * scale);
            int left = (getWidth() - w) / 2;
            int top = (getHeight() - h) / 2;
            image.setBounds(left, top, left + w, top + h);
        }
        image.draw(canvas);
    }
}
