import androidx.compose.material3.MaterialShapes;
import androidx.graphics.shapes.Cubic;
import androidx.graphics.shapes.RoundedPolygon;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Generates an SVG catalog directly from Compose Material 3's official
 * MaterialShapes RoundedPolygon instances. This keeps launcher artwork based
 * on the same source geometry used by Material 3 Expressive components.
 */
public final class MaterialShapeCatalog {
    private static final Map<String, Supplier<RoundedPolygon>> SHAPES = new LinkedHashMap<>();

    static {
        var material = MaterialShapes.Companion;
        SHAPES.put("Circle", material::getCircle);
        SHAPES.put("Square", material::getSquare);
        SHAPES.put("Slanted", material::getSlanted);
        SHAPES.put("Arch", material::getArch);
        SHAPES.put("Fan", material::getFan);
        SHAPES.put("Arrow", material::getArrow);
        SHAPES.put("SemiCircle", material::getSemiCircle);
        SHAPES.put("Oval", material::getOval);
        SHAPES.put("Pill", material::getPill);
        SHAPES.put("Triangle", material::getTriangle);
        SHAPES.put("Diamond", material::getDiamond);
        SHAPES.put("ClamShell", material::getClamShell);
        SHAPES.put("Pentagon", material::getPentagon);
        SHAPES.put("Gem", material::getGem);
        SHAPES.put("Sunny", material::getSunny);
        SHAPES.put("VerySunny", material::getVerySunny);
        SHAPES.put("Cookie4Sided", material::getCookie4Sided);
        SHAPES.put("Cookie6Sided", material::getCookie6Sided);
        SHAPES.put("Cookie7Sided", material::getCookie7Sided);
        SHAPES.put("Cookie9Sided", material::getCookie9Sided);
        SHAPES.put("Cookie12Sided", material::getCookie12Sided);
        SHAPES.put("Ghostish", material::getGhostish);
        SHAPES.put("Clover4Leaf", material::getClover4Leaf);
        SHAPES.put("Clover8Leaf", material::getClover8Leaf);
        SHAPES.put("Burst", material::getBurst);
        SHAPES.put("SoftBurst", material::getSoftBurst);
        SHAPES.put("Boom", material::getBoom);
        SHAPES.put("SoftBoom", material::getSoftBoom);
        SHAPES.put("Flower", material::getFlower);
        SHAPES.put("Puffy", material::getPuffy);
        SHAPES.put("PuffyDiamond", material::getPuffyDiamond);
        SHAPES.put("PixelCircle", material::getPixelCircle);
        SHAPES.put("PixelTriangle", material::getPixelTriangle);
        SHAPES.put("Bun", material::getBun);
        SHAPES.put("Heart", material::getHeart);
    }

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

    public static void main(String[] args) throws IOException {
        if (args.length != 1) {
            throw new IllegalArgumentException("Usage: MaterialShapeCatalog <output.svg>");
        }

        int columns = 7;
        int cell = 180;
        int rows = (SHAPES.size() + columns - 1) / columns;
        int width = columns * cell;
        int height = rows * cell;

        var svg = new StringBuilder();
        svg.append(String.format(
                Locale.US,
                "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"%d\" height=\"%d\" viewBox=\"0 0 %d %d\">",
                width, height, width, height
        ));
        svg.append("<rect width=\"100%\" height=\"100%\" fill=\"#F8FAFF\"/>");

        int index = 0;
        for (var entry : SHAPES.entrySet()) {
            int column = index % columns;
            int row = index / columns;
            int x = column * cell;
            int y = row * cell;

            svg.append(String.format(
                    Locale.US,
                    "<g transform=\"translate(%d %d)\">",
                    x + 35, y + 20
            ));
            svg.append("<path d=\"")
                    .append(svgPath(entry.getValue().get()))
                    .append("\" transform=\"scale(110)\" fill=\"#3F7EF3\"/>");
            svg.append(String.format(
                    Locale.US,
                    "<text x=\"55\" y=\"145\" text-anchor=\"middle\" font-family=\"Arial,sans-serif\" font-size=\"13\" fill=\"#30323B\">%s</text>",
                    entry.getKey()
            ));
            svg.append("</g>");
            index++;
        }
        svg.append("</svg>");

        Files.writeString(Path.of(args[0]), svg.toString(), StandardCharsets.UTF_8);
    }
}
