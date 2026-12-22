package proplantuml.desktop;

import java.awt.GraphicsEnvironment;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;
import proplantuml.activity.Stencil;

/** Preferences belong to the editor profile and are never read from a diagram. */
final class PaletteSettings {
    enum Tab {
        FAVORITES("Избранное"), ALL("Все"), BASIC("Общие"), UML("UML"),
        UML25("UML 2.5"), BPMN("BPMN 2.0"), KUBERNETES("K8s"), IT("ИТ"), BUSINESS("Бизнес");

        final String label;
        Tab(String label){this.label=label;}
        boolean optional(){return this!=FAVORITES && this!=ALL;}
    }

    private final Preferences preferences;
    private final ArrayList<Stencil> favorites=new ArrayList<>();
    private final EnumSet<Tab> hidden=EnumSet.noneOf(Tab.class);

    static PaletteSettings local(){
        Preferences preferences=null;
        if(!GraphicsEnvironment.isHeadless()){
            try{preferences=Preferences.userRoot().node("proplantuml/palette");}
            catch(SecurityException ignored){ /* Retain settings for this session. */ }
        }
        return new PaletteSettings(preferences);
    }

    PaletteSettings(Preferences preferences){
        this.preferences=preferences;
        if(preferences==null)return;
        try{
            var savedFavorites=List.of(preferences.get("favorites","").split(","));
            for(String key:savedFavorites){
                try{
                    Stencil figure=Stencil.of(key);
                    if(!favorites.contains(figure))favorites.add(figure);
                }catch(IllegalArgumentException ignored){ /* Omit entries from other versions. */ }
            }
            var savedHidden=List.of(preferences.get("hiddenTabs","").split(","));
            for(Tab tab:Tab.values())if(tab.optional() && savedHidden.contains(tab.name()))hidden.add(tab);
        }catch(SecurityException ignored){ /* Retain settings for this session. */ }
    }

    List<Stencil> favorites(){return List.copyOf(favorites);}
    boolean favorite(Stencil figure){return favorites.contains(figure);}
    boolean visible(Tab tab){return !hidden.contains(tab);}

    void add(Stencil figure){
        if(favorites.contains(figure))return;
        favorites.add(figure);
        saveFavorites();
    }

    void remove(Stencil figure){
        if(favorites.remove(figure))saveFavorites();
    }

    void reorder(Stencil figure,int gap){
        int from=favorites.indexOf(figure);
        if(from<0 || gap==from || gap==from+1)return;
        favorites.remove(from);
        favorites.add(gap>from?gap-1:gap,figure);
        saveFavorites();
    }

    void hide(EnumSet<Tab> tabs){
        hidden.clear();
        for(Tab tab:tabs)if(tab.optional())hidden.add(tab);
        save("hiddenTabs",String.join(",",hidden.stream().map(Tab::name).toList()));
    }

    void replace(List<Stencil> list){favorites.clear();favorites.addAll(list);saveFavorites();}
    private void saveFavorites(){
        save("favorites",String.join(",",favorites.stream().map(Stencil::key).toList()));
    }

    private void save(String key,String value){
        if(preferences==null)return;
        try{
            preferences.put(key,value);
            preferences.flush();
        }catch(SecurityException | BackingStoreException ignored){ /* Retain settings for this session. */ }
    }
}
