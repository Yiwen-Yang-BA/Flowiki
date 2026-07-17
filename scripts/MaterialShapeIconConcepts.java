import androidx.compose.material3.MaterialShapes;
import androidx.graphics.shapes.Cubic;
import androidx.graphics.shapes.RoundedPolygon;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/** Builds launcher-icon studies entirely from official MaterialShapes geometry. */
public final class MaterialShapeIconConcepts {
    private static String svgPath(RoundedPolygon polygon) {
        var cubics = polygon.normalized().getCubics();
        if (cubics.isEmpty()) return "";
        var first = cubics.get(0);
        var path = new StringBuilder();
        path.append(String.format(Locale.US, "M%.5f %.5f", first.getAnchor0X(), first.getAnchor0Y()));
        for (Cubic cubic : cubics) {
            path.append(String.format(
                    Locale.US,
                    "C%.5f %.5f %.5f %.5f %.5f %.5f",
                    cubic.getControl0X(), cubic.getControl0Y(),
                    cubic.getControl1X(), cubic.getControl1Y(),
                    cubic.getAnchor1X(), cubic.getAnchor1Y()
            ));
        }
        return path.append('Z').toString();
    }

    private static String shape(
            RoundedPolygon polygon,
            float x,
            float y,
            float width,
            float height,
            float rotation,
            String fill
    ) {
        float centerX = x + width / 2f;
        float centerY = y + height / 2f;
        return String.format(
                Locale.US,
                "<path d=\"%s\" fill=\"%s\" transform=\"translate(%.2f %.2f) rotate(%.2f %.2f %.2f) scale(%.2f %.2f)\"/>",
                svgPath(polygon), fill, x, y, rotation,
                width / 2f, height / 2f, width, height
        );
    }

    private static void cellStart(StringBuilder svg, int x, String label) {
        svg.append(String.format(Locale.US, "<g transform=\"translate(%d 0)\">", x));
        svg.append("<rect x=\"18\" y=\"18\" width=\"476\" height=\"476\" rx=\"112\" fill=\"#F8FAFF\"/>");
        svg.append(String.format(Locale.US,
                "<text x=\"256\" y=\"485\" text-anchor=\"middle\" font-family=\"Arial,sans-serif\" font-size=\"20\" font-weight=\"700\" fill=\"#30323B\">%s</text>",
                label));
    }

    private static void cellEnd(StringBuilder svg) {
        svg.append("</g>");
    }

    public static void main(String[] args) throws IOException {
        if (args.length != 1) {
            throw new IllegalArgumentException("Usage: MaterialShapeIconConcepts <output.svg>");
        }
        var material = MaterialShapes.Companion;
        var svg = new StringBuilder();
        svg.append("<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"1536\" height=\"512\" viewBox=\"0 0 1536 512\">");
        svg.append("<defs>");
        svg.append("<linearGradient id=\"cool\" x1=\"0\" y1=\"1\" x2=\"1\" y2=\"0\"><stop offset=\"0\" stop-color=\"#8057E8\"/><stop offset=\"0.52\" stop-color=\"#536DF2\"/><stop offset=\"1\" stop-color=\"#3F8AF7\"/></linearGradient>");
        svg.append("<radialGradient id=\"warm\" cx=\"0.82\" cy=\"0.18\" r=\"1.05\"><stop offset=\"0\" stop-color=\"#F45B67\"/><stop offset=\"0.42\" stop-color=\"#FBBC04\"/><stop offset=\"0.78\" stop-color=\"#7EC447\"/><stop offset=\"1\" stop-color=\"#34A853\"/></radialGradient>");
        svg.append("<linearGradient id=\"rainbow\" x1=\"0\" y1=\"1\" x2=\"1\" y2=\"0\"><stop offset=\"0\" stop-color=\"#34A853\"/><stop offset=\"0.25\" stop-color=\"#FBBC04\"/><stop offset=\"0.5\" stop-color=\"#EA4335\"/><stop offset=\"0.73\" stop-color=\"#A142F4\"/><stop offset=\"1\" stop-color=\"#4285F4\"/></linearGradient>");
        svg.append("</defs><rect width=\"1536\" height=\"512\" fill=\"#EDEFF7\"/>");

        // A: Free canvas — creative burst + sheet + two expressive mark strokes.
        cellStart(svg, 0, "A");
        svg.append(shape(material.getSoftBurst(), 72, 164, 264, 264, -8, "url(#warm)"));
        svg.append(shape(material.getGhostish(), 196, 72, 258, 286, 5, "url(#cool)"));
        svg.append(shape(material.getPill(), 176, 254, 128, 35, -24, "#FFFFFF"));
        svg.append(shape(material.getPill(), 274, 229, 118, 34, 18, "#FFFFFF"));
        cellEnd(svg);

        // B: Expressive page — flower + slanted canvas + two official Pill marks.
        cellStart(svg, 512, "B");
        svg.append(shape(material.getFlower(), 68, 106, 286, 286, -8, "url(#warm)"));
        svg.append(shape(material.getSlanted(), 190, 112, 270, 288, 4, "url(#cool)"));
        svg.append(shape(material.getPill(), 255, 211, 132, 31, 1, "#FFFFFF"));
        svg.append(shape(material.getPill(), 265, 263, 96, 27, -2, "#FFFFFF"));
        cellEnd(svg);

        // C: One strong expressive silhouette with a small page/idea inset.
        cellStart(svg, 1024, "C");
        svg.append(shape(material.getPuffy(), 91, 91, 330, 330, -7, "url(#rainbow)"));
        svg.append(shape(material.getGhostish(), 208, 178, 146, 160, 6, "#FFFFFF"));
        svg.append(shape(material.getPuffyDiamond(), 271, 220, 56, 56, 0, "url(#cool)"));
        cellEnd(svg);

        svg.append("</svg>");
        Files.writeString(Path.of(args[0]), svg.toString(), StandardCharsets.UTF_8);
    }
}
