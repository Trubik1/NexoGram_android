package com.radolyn.ayugram.nexogram;

import android.graphics.Matrix;
import android.graphics.Path;
import android.graphics.RectF;
import com.radolyn.ayugram.nexogram.NexogramDesign.Shape;
import org.telegram.messenger.AndroidUtilities;
import java.util.EnumMap;

/** One immutable source per silhouette. Never expose a mutable cached Path to the UI or PNG renderer. */
final class NexogramShapePath {
    private static final EnumMap<Shape, Path> originals = new EnumMap<>(Shape.class);

    private NexogramShapePath() {}

    static Path fit(Shape shape, RectF target) {
        Path path = copy(shape == null ? Shape.CIRCLE : shape);
        RectF bounds = new RectF();
        path.computeBounds(bounds, true);
        Matrix matrix = new Matrix();
        matrix.setRectToRect(bounds, target, Matrix.ScaleToFit.CENTER);
        path.transform(matrix);
        return path;
    }

    private static synchronized Path copy(Shape shape) {
        Path source = originals.get(shape);
        if (source == null) {
            source = new Path();
            if (shape != Shape.CIRCLE) {
                try {
                    float[] c = NexogramShapeContour.parse(AndroidUtilities.readRes(NexogramExpressive.shapeRawRes(shape)));
                    source.moveTo(c[c.length - 2], c[c.length - 1]);
                    for (int i = 0; i < c.length; i += 6) {
                        source.cubicTo(c[i], c[i + 1], c[i + 2], c[i + 3], c[i + 4], c[i + 5]);
                    }
                    source.close();
                } catch (RuntimeException error) {
                    source.reset();
                }
            }
            if (source.isEmpty()) source.addCircle(256, 256, 256, Path.Direction.CW);
            originals.put(shape, source);
        }
        return new Path(source);
    }
}
