package proplantuml.desktop;

import java.awt.*;
import java.awt.font.FontRenderContext;
import java.awt.geom.PathIterator;
import java.nio.charset.StandardCharsets;
import proplantuml.layout.Scene;

/** Static SVG. Only visible labels enter the file as escaped character data. */
final class Svg implements Painter.Drawing {
    private static final FontRenderContext METRICS=new FontRenderContext(null,true,true);
    private static final int LIMIT=12*1024*1024;
    private final StringBuilder out=new StringBuilder();
    private Font font;
    private BasicStroke stroke;
    private String color;

    static byte[] render(Scene scene){
        var svg=new Svg();
        var b=scene.bounds();
        int w=(int)Math.ceil(b.getWidth()),h=(int)Math.ceil(b.getHeight());
        if(w<=0 || h<=0)throw new IllegalArgumentException("Пустая область SVG");
        // Bound the default display size while keeping all coordinates in the viewBox.
        double scale=Math.min(1,4096.0/Math.max(w,h));
        svg.out.append("<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"").append(w*scale)
            .append("\" height=\"").append(h*scale).append("\" viewBox=\"")
            .append(b.getX()).append(' ').append(b.getY()).append(' ').append(w).append(' ').append(h)
            .append("\" font-family=\"Arial, sans-serif\" text-anchor=\"middle\">\n");
        svg.setColor(Color.WHITE);
        svg.fill(new java.awt.geom.Rectangle2D.Double(b.getX(),b.getY(),w,h));
        Painter.paint(svg,scene,null,false,Theme.LIGHT);
        svg.checkSize();
        return svg.out.append("</svg>\n").toString().getBytes(StandardCharsets.UTF_8);
    }

    private void checkSize(){
        if(out.length()>LIMIT)throw new IllegalArgumentException("Слишком много деталей для SVG");
    }
    public void rotate(int degrees,double x,double y){
        if(degrees<0)out.append("</g>");
        else out.append("<g transform='rotate(").append(degrees).append(" ").append(x).append(" ").append(y).append(")'>");
    }
    public void setColor(Color c){color="#"+Integer.toHexString(c.getRGB()).substring(2);}
    public void setFont(Font font){this.font=font;}
    public void setStroke(BasicStroke stroke){this.stroke=stroke;}
    public int width(String value){return (int)Math.round(font.getStringBounds(value,METRICS).getWidth());}
    public void center(String value,double x,double y){
        checkSize();
        var metrics=font.getLineMetrics(value,METRICS);
        out.append("<text x=\"").append(x).append("\" y=\"").append(y+(metrics.getAscent()-metrics.getDescent())/2)
            .append("\" fill=\"").append(color).append("\" font-size=\"").append(font.getSize())
            .append("\" font-weight=\"").append(font.isBold()?"bold":"normal").append("\" xml:space=\"preserve\">");
        for(int i=0;i<value.length();){
            int cp=value.codePointAt(i);
            i+=Character.charCount(cp);
            switch(cp){
                case '&' -> out.append("&amp;");
                case '<' -> out.append("&lt;");
                case '>' -> out.append("&gt;");
                default -> {
                    if((cp<32 && cp!=9) || (cp>=0xd800 && cp<=0xdfff) || cp==0xfffe || cp==0xffff)
                        throw new IllegalArgumentException("В подписи недопустимый символ XML");
                    out.appendCodePoint(cp);
                }
            }
        }
        out.append("</text>\n");
    }
    public void fill(Shape shape){path(shape,true);}
    public void draw(Shape shape){path(shape,false);}
    private void path(Shape shape,boolean fill){
        checkSize();
        out.append("<path d=\"");
        double[] xy=new double[6];
        for(var it=shape.getPathIterator(null);!it.isDone();it.next()){
            int segment=it.currentSegment(xy);
            out.append("MLQCZ".charAt(segment));
            int count=switch(segment){
                case PathIterator.SEG_CLOSE -> 0;
                case PathIterator.SEG_QUADTO -> 4;
                case PathIterator.SEG_CUBICTO -> 6;
                default -> 2;
            };
            for(int i=0;i<count;i++)out.append(' ').append(Math.round(xy[i]*1000)/1000.0);
        }
        if(fill)out.append("\" fill=\"").append(color);
        else {
            out.append("\" fill=\"none\" stroke=\"").append(color).append("\" stroke-width=\"").append(stroke.getLineWidth());
            if(stroke.getEndCap()==BasicStroke.CAP_ROUND)out.append("\" stroke-linecap=\"round");
            if(stroke.getLineJoin()==BasicStroke.JOIN_ROUND)out.append("\" stroke-linejoin=\"round");
            var dash=stroke.getDashArray();
            if(dash!=null){
                out.append("\" stroke-dasharray=\"");
                for(float step:dash)out.append(step).append(' ');
            }
        }
        out.append("\"/>\n");
    }
}
