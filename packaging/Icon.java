import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.*;
import javax.imageio.ImageIO;

/** Generate the application icon using only Java2D at build time. */
public class Icon {
    public static void main(String[] args)throws Exception{
        BufferedImage im=new BufferedImage(1024,1024,BufferedImage.TYPE_INT_ARGB);
        Graphics2D g=im.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setPaint(new GradientPaint(80,60,new Color(0x203D55),940,950,new Color(0x0F2034)));
        g.fillRoundRect(74,74,876,876,206,206);
        g.setStroke(new BasicStroke(34,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
        g.setColor(new Color(0xE2F8F3));
        g.drawLine(512,345,512,550);
        g.drawLine(281,550,743,550);
        g.drawLine(281,550,281,705);
        g.drawLine(743,550,743,705);
        g.setColor(new Color(0x58DBBA));
        g.fillPolygon(new int[]{512,698,512,326},new int[]{163,302,441,302},4);
        g.setColor(Color.WHITE);
        g.fillRoundRect(169,661,224,132,46,46);
        g.fillRoundRect(631,661,224,132,46,46);
        g.dispose();
        if(args[0].endsWith(".ico")){
            var icon=new BufferedImage(256,256,BufferedImage.TYPE_INT_ARGB);
            var scaled=icon.createGraphics();
            scaled.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            scaled.drawImage(im,0,0,256,256,null);
            scaled.dispose();
            var png=new ByteArrayOutputStream();
            ImageIO.write(icon,"png",png);
            var header=java.nio.ByteBuffer.allocate(22).order(java.nio.ByteOrder.LITTLE_ENDIAN);
            header.putShort((short)0).putShort((short)1).putShort((short)1);
            header.putInt(0).putShort((short)1).putShort((short)32).putInt(png.size()).putInt(22);
            try(var file=new FileOutputStream(args[0])){
                file.write(header.array());png.writeTo(file);
            }
            return;
        }
        // ICNS image records store PNG data with an 8-byte type/size header.
        var body=new ByteArrayOutputStream();
        var records=new DataOutputStream(body);
        String[] formats={"icp4","icp5","icp6","ic07","ic08","ic09","ic10"};
        int size=16;
        for(String type:formats){
            var scaled=new BufferedImage(size,size,BufferedImage.TYPE_INT_ARGB);
            var graphics=scaled.createGraphics();
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.drawImage(im,0,0,size,size,null);
            graphics.dispose();
            var png=new ByteArrayOutputStream();
            ImageIO.write(scaled,"png",png);
            records.writeBytes(type);records.writeInt(png.size()+8);
            png.writeTo(records);
            size*=2;
        }
        try(var file=new DataOutputStream(new FileOutputStream(args[0]))){
            file.writeBytes("icns");file.writeInt(body.size()+8);body.writeTo(file);
        }
    }
}
