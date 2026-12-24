package bmstrainingtool;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.NinePatch;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator.FreeTypeFontParameter;
import com.badlogic.gdx.utils.Align;

import java.util.HashMap;
import java.util.Map;

/**
 * Draws in a 1080-unit-high space with the origin at the top left, whatever the window size is.
 * Fonts are rasterized at the real pixel size so text stays sharp.
 */
final class Painter {
    static final float HEIGHT = 1080;
    /** The configured font can be missing: the official download of 0.9.0 contains none. */
    private static final String[] FALLBACK_FONTS = {"font/VL-Gothic-Regular.ttf", "C:/Windows/Fonts/meiryo.ttc",
        "C:/Windows/Fonts/YuGothM.ttc", "C:/Windows/Fonts/msgothic.ttc"};
    private static final int CORNER = 48;

    private final SpriteBatch batch = new SpriteBatch();
    private final GlyphLayout layout = new GlyphLayout();
    private final Color color = new Color();
    private final FreeTypeFontGenerator generator;
    private final Map<Integer, BitmapFont> fonts = new HashMap<>();
    private final Texture disc = corner(false);
    private final Texture ring = corner(true);
    private final NinePatch fill = new NinePatch(disc, CORNER, CORNER, CORNER, CORNER);
    private final NinePatch line = new NinePatch(ring, CORNER, CORNER, CORNER, CORNER);
    private float scale;
    private int screenHeight;
    private float alpha = 1;

    Painter(String fontPath) {
        generator = new FreeTypeFontGenerator(findFont(fontPath));
    }

    private static FileHandle findFont(String configured) {
        FileHandle font = Gdx.files.internal(configured);
        for (int i = 0; !font.exists() && i < FALLBACK_FONTS.length; i++) {
            font = Gdx.files.internal(FALLBACK_FONTS[i]);
        }
        return font;
    }

    private static Texture corner(boolean outline) {
        int size = CORNER * 2 + 2;
        Pixmap pixmap = new Pixmap(size, size, Pixmap.Format.RGBA8888);
        pixmap.setBlending(Pixmap.Blending.None);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                double dx = Math.max(0, Math.max(CORNER - (x + 0.5), x + 0.5 - (size - CORNER)));
                double dy = Math.max(0, Math.max(CORNER - (y + 0.5), y + 0.5 - (size - CORNER)));
                double inside = CORNER - Math.hypot(dx, dy);
                double edge = Math.min(Math.min(x + 0.5, size - x - 0.5), Math.min(y + 0.5, size - y - 0.5));
                double depth = Math.min(inside, edge);
                double a = Math.min(1, Math.max(0, inside + 0.5));
                if (outline) {
                    a *= Math.min(1, Math.max(0, 6.5 - depth));
                }
                pixmap.drawPixel(x, y, 0xffffff00 | (int) Math.round(a * 255));
            }
        }
        Texture texture = new Texture(pixmap, true);
        texture.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear);
        pixmap.dispose();
        return texture;
    }

    void begin() {
        int width = Gdx.graphics.getWidth();
        int height = Gdx.graphics.getHeight();
        if (height != screenHeight) {
            screenHeight = height;
            scale = height / HEIGHT;
            fonts.values().forEach(BitmapFont::dispose);
            fonts.clear();
        }
        batch.getProjectionMatrix().setToOrtho2D(0, 0, width, height);
        batch.setBlendFunction(com.badlogic.gdx.graphics.GL20.GL_SRC_ALPHA,
                com.badlogic.gdx.graphics.GL20.GL_ONE_MINUS_SRC_ALPHA);
        batch.begin();
    }

    void end() {
        batch.end();
    }

    float width() {
        return Gdx.graphics.getWidth() * HEIGHT / Gdx.graphics.getHeight();
    }

    float mouseX() {
        return Gdx.input.getX() * HEIGHT / Gdx.graphics.getHeight();
    }

    float mouseY() {
        return Gdx.input.getY() * HEIGHT / Gdx.graphics.getHeight();
    }

    /** Multiplies the opacity of everything drawn afterwards. */
    void setAlpha(float value) {
        alpha = value;
    }

    void box(float x, float y, float w, float h, float radius, int rgb, float a) {
        patch(fill, x, y, w, h, radius, rgb, a);
    }

    void outline(float x, float y, float w, float h, float radius, int rgb, float a) {
        patch(line, x, y, w, h, radius, rgb, a);
    }

    private void patch(NinePatch patch, float x, float y, float w, float h, float radius, int rgb, float a) {
        float ratio = Math.min(radius, Math.min(w, h) / 2) * scale / CORNER;
        set(rgb, a);
        batch.setColor(color);
        patch.draw(batch, x * scale, screenHeight - (y + h) * scale, 0, 0, w * scale / ratio, h * scale / ratio,
                ratio, ratio, 0);
        batch.setColor(Color.WHITE);
    }

    /** Draws one line with its top at y, shortened with an ellipsis to fit maxWidth. Returns its width. */
    float text(String text, float x, float y, float size, int rgb, float a, float maxWidth, int align) {
        BitmapFont font = font(size);
        set(rgb, a);
        font.setColor(color);
        layout.setText(font, text, 0, text.length(), color, maxWidth * scale, align, false, "…");
        font.draw(batch, layout, x * scale, screenHeight - y * scale);
        return layout.width / scale;
    }

    float text(String text, float x, float y, float size, int rgb) {
        return text(text, x, y, size, rgb, 1, 2000, Align.left);
    }

    void centered(String text, float x, float y, float w, float size, int rgb) {
        text(text, x, y, size, rgb, 1, w, Align.center);
    }

    float measure(String text, float size) {
        layout.setText(font(size), text);
        return layout.width / scale;
    }

    private void set(int rgb, float a) {
        color.set((rgb >> 16 & 255) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f, a * alpha);
    }

    private BitmapFont font(float size) {
        return fonts.computeIfAbsent(Math.max(8, Math.round(size * scale)), pixels -> {
            FreeTypeFontParameter parameter = new FreeTypeFontParameter();
            parameter.size = pixels;
            parameter.incremental = true;
            parameter.minFilter = Texture.TextureFilter.Linear;
            parameter.magFilter = Texture.TextureFilter.Linear;
            return generator.generateFont(parameter);
        });
    }
}
