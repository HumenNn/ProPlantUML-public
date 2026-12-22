package proplantuml.desktop;

import java.util.*;
import proplantuml.activity.Review.Rule;
import proplantuml.activity.Stencil;
import proplantuml.desktop.PaletteSettings.Tab;

record ProfileSettings(String keys,boolean grid,boolean map,EnumSet<Rule> rules,List<Stencil> favorites,EnumSet<Tab> hidden,String fill,String ink){
    static void checkColors(String colors){
        if(!colors.matches("#[a-fA-F0-9]{6}(,#[a-fA-F0-9]{6}){6}"))throw new IllegalArgumentException();
    }
    static ProfileSettings parse(String text){
        try{
            if(text.length()>16384)throw new IllegalArgumentException();
            String[] v=text.split("\n",-1);
            if(v.length!=9||!v[0].equals("ProPlantUML-settings-1")||!Workbench.validKeys(v[1])
                ||!v[2].matches("true|false")||!v[3].matches("true|false"))throw new IllegalArgumentException();
            var rules=EnumSet.of(Rule.CORE);
            for(String key:v[4].split(","))rules.add(Rule.valueOf(key));
            var favorites=new LinkedHashSet<Stencil>();
            if(!v[5].isEmpty())for(String key:v[5].split(","))favorites.add(Stencil.of(key));
            var hidden=EnumSet.noneOf(Tab.class);
            if(!v[6].isEmpty())for(String key:v[6].split(","))hidden.add(Tab.valueOf(key));
            checkColors(v[7]);checkColors(v[8]);
            return new ProfileSettings(v[1],Boolean.parseBoolean(v[2]),Boolean.parseBoolean(v[3]),rules,List.copyOf(favorites),hidden,v[7],v[8]);
        }catch(IllegalArgumentException ex){throw new IllegalArgumentException("Недопустимый формат настроек");}
    }
}
