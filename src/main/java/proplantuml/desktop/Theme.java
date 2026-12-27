package proplantuml.desktop;

import java.awt.*;

/** Palette shared by the desktop and headless rendering. */
enum Theme {
    LIGHT(false), DARK(true);

    final boolean dark;
    final Color ink,accent,wire,paper,border,surface,grid,card,stroke,decision,outline,
            label,selection,keyword,comment,muted,warning,header,veil,drag;

    Theme(boolean dark){
        this.dark=dark;
        ink=choose(0x192D42,0xE7EFF7);            accent=choose(0x007A70,0x67E0C1);
        wire=choose(0x51677F,0xA7BCD1);           paper=choose(0xF5F8FB,0x101923);
        border=choose(0xDCE4EA,0x344354);         surface=choose(0xFFFFFF,0x17222F);
        grid=choose(0xDBE3EB,0x273746);           card=choose(0xFFFFFF,0x203446);
        stroke=choose(0x7197A5,0x7EA4C2);         decision=choose(0xFFF5DD,0x3A3024);
        outline=choose(0xB78021,0xF5BD60);        label=choose(0xE6F3F0,0x143B3C);
        selection=choose(0xC2E8E2,0x305A70);      keyword=choose(0x5844A2,0xC9ABFF);
        comment=choose(0x546D81,0x95AEC1);        muted=choose(0x64778A,0x8FA6BB);
        warning=choose(0xAB451E,0xFFB387);        header=choose(0x192D42,0x0C141E);
        drag=new Color(accent.getRed(),accent.getGreen(),accent.getBlue(),56);
        veil=new Color(paper.getRed(),paper.getGreen(),paper.getBlue(),175);
    }
    private Color choose(int day,int night){return new Color(dark?night:day);}

}
