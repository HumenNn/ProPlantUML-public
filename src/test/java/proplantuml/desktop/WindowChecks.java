package proplantuml.desktop;

import java.awt.*;
import java.awt.event.*;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.concurrent.*;
import java.util.EnumSet;
import java.util.List;
import java.util.HashMap;
import java.util.prefs.AbstractPreferences;
import proplantuml.activity.Stencil;
import proplantuml.desktop.PaletteSettings.Tab;
import javax.imageio.ImageIO;
import javax.swing.*;
import proplantuml.layout.Scene;
import proplantuml.activity.Model.Kind;

public final class WindowChecks {
    private static Workbench w;
    private static Board board;
    private static CodePane editor;
    private static JButton undo,redo,themeButton;
    private static void visit(Container c){
        c.doLayout();
        if(c instanceof JButton b && "Тёмная тема".equals(b.getText()))themeButton=b;
        if(c instanceof CodePane pane)editor=pane;
        if(c instanceof Board b)board=b;
        if(c instanceof JButton b && "↶".equals(b.getText()))undo=b;
        if(c instanceof JButton b && "↷".equals(b.getText()))redo=b;
        for(Component child:c.getComponents()) if(child instanceof Container cc)visit(cc);
    }
    private static void await(Callable<Boolean> done)throws Exception{
        for(int i=0;i<200;i++){
            FutureTask<Boolean> f=new FutureTask<>(done);
            SwingUtilities.invokeAndWait(f);
            if(f.get())return;
            Thread.sleep(25);
        }
        throw new AssertionError("UI state did not converge");
    }
    private static void emit(int event,int x,int y,int button){
        board.dispatchEvent(new MouseEvent(board,event,System.currentTimeMillis(),0,x,y,1,false,button));
    }
    private static JButton returnButton(){
        return PaletteChecks.find(board,JButton.class,"Вернуться к модели");
    }

    private static void verifyReturnToModel(){
        var button=returnButton();
        if(button.isVisible())throw new AssertionError("return button on visible model");
        String source=editor.content();
        boolean undoBefore=undo.isEnabled();
        var scaleBefore=board.at(new Point(400,0)).x()-board.at(new Point(0,0)).x();
        emit(MouseEvent.MOUSE_PRESSED,8,8,MouseEvent.BUTTON2);
        emit(MouseEvent.MOUSE_DRAGGED,18,18,MouseEvent.NOBUTTON);
        if(button.isVisible())throw new AssertionError("return button while model partly visible");
        int distance=board.getWidth()*2;
        emit(MouseEvent.MOUSE_DRAGGED,distance,18,MouseEvent.NOBUTTON);
        emit(MouseEvent.MOUSE_RELEASED,distance,18,MouseEvent.BUTTON2);
        if(!button.isVisible())throw new AssertionError("return button after panning");
        preview("return-to-model");
        button.doClick(0);
        var scaleAfter=board.at(new Point(400,0)).x()-board.at(new Point(0,0)).x();
        if(button.isVisible() || Math.abs(scaleAfter-scaleBefore)>1 || !editor.content().equals(source)
                || undoBefore!=undo.isEnabled())throw new AssertionError("return changed zoom, source or undo");
        board.fit();
    }
    private static void verifyConnectedReturn(){
        var scene=PaletteChecks.scene("""
                @startuml
                allowmixing
                rectangle "L1" as L1
                rectangle "L2" as L2
                rectangle "L3" as L3
                rectangle "R1" as R1
                rectangle "R2" as R2
                rectangle "R3" as R3
                rectangle "R4" as R4
                ' @proplantuml v1 pos L1 -70000 0
                ' @proplantuml v1 pos L2 -69700 0
                ' @proplantuml v1 pos L3 -69400 0
                ' @proplantuml v1 pos R1 70000 0
                ' @proplantuml v1 pos R2 70300 0
                ' @proplantuml v1 pos R3 -10000 9000
                ' @proplantuml v1 pos R4 -10000 10000
                R1 --> R2
                R2 --> R3
                R3 --> R4
                @enduml
                """);
        var target=ModelFocus.target(scene,new Rectangle2D.Double(-300,-200,800,540));
        if(target==null || target.x()!=70150 || target.y()!=0)
            throw new AssertionError("return to densest part of the largest connected group");
    }
    private static void preview(String name){
        visit(w);visit(w);
        var image=new BufferedImage(w.getWidth(),w.getHeight(),BufferedImage.TYPE_INT_RGB);
        var graphics=image.createGraphics();w.printAll(graphics);graphics.dispose();
        try{ImageIO.write(image,"png",new File("build/preview-"+name+".png"));}
        catch(IOException e){throw new UncheckedIOException(e);}
    }
    private static void dragFigure(JComponent tile,JComponent target,int x,int y){
        var point=SwingUtilities.convertPoint(target,new Point(x,y),tile);
        long now=System.currentTimeMillis();
        tile.dispatchEvent(new MouseEvent(tile,MouseEvent.MOUSE_PRESSED,now,InputEvent.BUTTON1_DOWN_MASK,
                12,12,1,false,MouseEvent.BUTTON1));
        tile.dispatchEvent(new MouseEvent(tile,MouseEvent.MOUSE_DRAGGED,now,InputEvent.BUTTON1_DOWN_MASK,
                point.x,point.y,1,false,MouseEvent.NOBUTTON));
        tile.dispatchEvent(new MouseEvent(tile,MouseEvent.MOUSE_RELEASED,now,0,
                point.x,point.y,1,false,MouseEvent.BUTTON1));
    }

    private static void verifyPalettePreferences(){
        // Isolate automated checks from the user's profile and sandboxed OS preferences.
        var values=new HashMap<String,String>();
        var profile=new AbstractPreferences(null,""){
            protected void putSpi(String key,String value){values.put(key,value);}
            protected String getSpi(String key){return values.get(key);}
            protected void removeSpi(String key){values.remove(key);}
            protected String[] keysSpi(){return values.keySet().toArray(String[]::new);}
            protected String[] childrenNamesSpi(){return new String[0];}
            protected AbstractPreferences childSpi(String name){throw new UnsupportedOperationException();}
            protected void removeNodeSpi(){values.clear();}
            protected void syncSpi(){}
            protected void flushSpi(){}
        };
        var recovery=new proplantuml.storage.Recovery(profile);
        if(!recovery.mark(java.nio.file.Path.of("demo.puml.20261217-010101-001.puml"),new byte[]{1})||!recovery.pending().isEmpty())
            throw new AssertionError("live recovery owner");
        values.replaceAll((key,value)->value.replaceFirst("^[0-9]+","2147483646"));
        if(recovery.pending().size()!=1)throw new AssertionError("recovery marker");
        recovery.clear();
        if(!recovery.pending().isEmpty())throw new AssertionError("clean shutdown");
        var settings=new PaletteSettings(profile);
        settings.add(Stencil.CLASS);
        settings.add(Stencil.POD);
        settings.add(Stencil.CLASS);
        settings.reorder(Stencil.POD,0);
        settings.hide(EnumSet.of(Tab.KUBERNETES,Tab.FAVORITES));
        var restored=new PaletteSettings(profile);
        if(!restored.favorites().equals(List.of(Stencil.POD,Stencil.CLASS))
                || restored.visible(Tab.KUBERNETES) || !restored.visible(Tab.FAVORITES))
            throw new AssertionError("saved palette preferences");
        restored.remove(Stencil.POD);
        if(!new PaletteSettings(profile).favorites().equals(List.of(Stencil.CLASS)))
            throw new AssertionError("remove favorite");
    }

    private static JComponent verifyFavorites(Palette palette,JTextField filter,JComponent tile){
        var favoriteTab=PaletteChecks.find(palette,JButton.class,"Избранное");
        var umlTab=PaletteChecks.find(palette,JButton.class,"UML");
        dragFigure(tile,favoriteTab,favoriteTab.getWidth()/2,favoriteTab.getHeight()/2);
        visit(w);
        if(PaletteChecks.find(palette,JComponent.class,"class")==null)throw new AssertionError("favorite drop");
        umlTab.doClick(0);
        visit(w);
        tile=PaletteChecks.find(palette,JComponent.class,"class");
        if(tile==null)throw new AssertionError("catalog copy");
        var item=PaletteChecks.find(palette,JComponent.class,"interface");
        dragFigure(item,favoriteTab,favoriteTab.getWidth()/2,favoriteTab.getHeight()/2);
        visit(w);
        var savedClass=PaletteChecks.find(palette,JComponent.class,"class");
        var savedInterface=PaletteChecks.find(palette,JComponent.class,"interface");
        if(savedClass.getX()>=savedInterface.getX())throw new AssertionError("append favorite");
        dragFigure(savedInterface,savedClass,6,savedClass.getHeight()/2);
        visit(w);
        if(savedClass.getX()<=savedInterface.getX())throw new AssertionError("favorite order");
        palette.hideTabs(EnumSet.of(Tab.UML));
        visit(w);
        if(PaletteChecks.find(palette,JButton.class,"UML")!=null ||
                PaletteChecks.find(palette,JComponent.class,"class")==null)
            throw new AssertionError("hidden tab affected favorites");
        PaletteChecks.find(palette,JButton.class,"Все").doClick(0);
        filter.setText("abstract class");
        visit(w);
        if(PaletteChecks.find(palette,JComponent.class,"abstract_class")!=null)
            throw new AssertionError("hidden section in search");
        favoriteTab.doClick(0);
        visit(w);
        if(!editor.content().equals(Workbench.BLANK))throw new AssertionError("favorite changed the document");
        preview("favorites");
        palette.hideTabs(EnumSet.noneOf(Tab.class));
        visit(w);
        return PaletteChecks.find(palette,JComponent.class,"class");
    }

    private static void workspaceChecks()throws Exception{
        var ref=new java.util.concurrent.atomic.AtomicReference<Workspace>();
        SwingUtilities.invokeAndWait(()->{
            var space=new Workspace(null);ref.set(space);space.setSize(1380,840);
            space.addPage(Workbench.CLASSES);visit(space);
        });
        var space=ref.get();
        try{
            await(()->space.current().canvas().ready&&space.current().canvas().scene.model().graph().size()==7);
            SwingUtilities.invokeAndWait(()->{
                var view=space.current();var canvas=view.canvas();var m=canvas.scene.model();
                canvas.ops.pick(m.graph().getFirst(),false);canvas.ops.pick(m.graph().get(1),true);
                canvas.ops.shortcut('D');
            });
            await(()->space.current().canvas().ready&&space.current().canvas().scene.model().graph().size()==10);
            SwingUtilities.invokeAndWait(()->{
                var view=space.current();var canvas=view.canvas();canvas.ops.group(true);
            });
            await(()->space.current().canvas().ready&&space.current().canvas().scene.model().source().text().contains("group="));
            SwingUtilities.invokeAndWait(()->{
                var canvas=space.current().canvas();
                canvas.ops.arrange(3);
            });
            await(()->space.current().canvas().ready);
            SwingUtilities.invokeAndWait(()->{
                var view=space.current();
                view.map();view.grid();visit(space);
                view.canvas().fit();
                var review=PaletteChecks.find(view,ReviewPane.class,null);
                review.setVisible(true);visit(space);
                var im=new BufferedImage(1380,840,BufferedImage.TYPE_INT_RGB);
                verifyTabTheme(space,im,Theme.LIGHT);
                view.toggleTheme();
                verifyTabTheme(space,im,Theme.DARK);
                view.toggleTheme();
                verifyTabTheme(space,im,Theme.LIGHT);
                var g=im.createGraphics();space.printAll(g);g.dispose();
                try{ImageIO.write(im,"png",new File("build/review-workspace.png"));}
                catch(IOException e){throw new UncheckedIOException(e);}
            });
        }finally{SwingUtilities.invokeAndWait(()->{for(var p:space.pages())p.shutdown();});}
    }

    private static void verifyTabTheme(Workspace space,BufferedImage image,Theme theme){
        visit(space);
        var g=image.createGraphics();
        try{space.printAll(g);}finally{g.dispose();}
        var viewport=PaletteChecks.find(space.tabs,JViewport.class,null);
        var row=(JPanel)viewport.getView();
        var selected=row.getComponent(space.pageIndex(space.current()));
        var marker=SwingUtilities.convertPoint(selected,selected.getWidth()/2,selected.getHeight()-1,space);
        var page=space.current().getBounds();
        if(page.x!=0||page.width!=space.getWidth())
            throw new AssertionError("Unexpected frame around the page");
        if(image.getRGB(space.getWidth()-2,5)!=theme.header.getRGB()||
                image.getRGB(marker.x,marker.y)!=theme.accent.getRGB())
            throw new AssertionError("Tab strip and selection must follow the theme");
    }

    private static void verifyResourceDrop() throws Exception {
        String before=proplantuml.storage.FilesLocal.open(java.nio.file.Path.of("examples/activity-resource-before.puml")).text();
        String expected=proplantuml.storage.FilesLocal.open(java.nio.file.Path.of("examples/activity-resource-strict.puml")).text();
        final Workbench[] tab=new Workbench[1];
        SwingUtilities.invokeAndWait(()->{
            tab[0]=new Workbench(null);
            tab[0].page(before);
            var strict=PaletteChecks.find(tab[0],JCheckBox.class,"strict-plantuml");
            strict.doClick(0);
        });
        try{
            await(()->tab[0].canvas().ready);
            SwingUtilities.invokeAndWait(()->{
                Board view=tab[0].canvas();
                view.setSize(960,640);
                view.fit();
                var slot=view.scene.edges().stream().filter(e->e.slot()!=null && e.slot().row()==3).findFirst().orElseThrow();
                var handle=slot.handle();
                var origin=view.at(new Point(0,0));
                var extent=view.at(new Point(1000,1000));
                int x=(int)Math.round(1000*(handle.x()-origin.x())/(extent.x()-origin.x()));
                int y=(int)Math.round(1000*(handle.y()-origin.y())/(extent.y()-origin.y()));
                view.begin(Stencil.POD);
                view.drop(new Point(x,y));
            });
            await(()->tab[0].canvas().ready && tab[0].canvas().scene.model().source().text().equals(expected));
            SwingUtilities.invokeAndWait(()->PaletteChecks.find(tab[0],JButton.class,"↶").doClick(0));
            await(()->tab[0].canvas().ready && tab[0].canvas().scene.model().source().text().equals(before));
        }finally{SwingUtilities.invokeAndWait(()->tab[0].shutdown());}
        System.out.println("OK: strict Pod drop and Undo through desktop controllers");
    }

    public static void main(String[] args)throws Exception{
        EngineChecks.run();
        ConnectionChecks.run();
        PresentationChecks.run();
        verifyResourceDrop();
        InteractionChecks.run();ReviewChecks.run();workspaceChecks();
        SwingUtilities.invokeAndWait(WindowChecks::verifyTabControls);
        SwingUtilities.invokeAndWait(WindowChecks::verifyGuides);
        verifyGrid();
        ExportChecks.run();
        PaletteChecks.run();
        StyleChecks.run();
        verifyPalettePreferences();
        verifyConnectedReturn();
        SwingUtilities.invokeAndWait(()->{
            w=new Workbench(null);w.setSize(1380,840);visit(w);
        });
        try{
            await(()->board.scene!=null);
            SwingUtilities.invokeAndWait(()->{
                visit(w);board.fit();
                verifyReturnToModel();
                var im=new BufferedImage(1380,840,BufferedImage.TYPE_INT_RGB);
                var g=im.createGraphics();w.printAll(g);g.dispose();
                try{ImageIO.write(im,"png",new File("build/preview.png"));}
                catch(IOException e){throw new UncheckedIOException(e);}
                editor.select(3,8);
                String source=editor.content();
                var lightSvg=Svg.render(board.scene);
                var light=Painter.render(board.scene,1);
                themeButton.doClick(0);visit(w);
                if(!"Светлая тема".equals(themeButton.getText()) || !UIManager.getColor("ToolTip.background").equals(Theme.DARK.surface))
                    throw new AssertionError("Dark controls");
                if(board.theme!=Theme.DARK || !editor.getBackground().equals(Theme.DARK.surface)
                        || !source.equals(editor.content()) || editor.getSelectionStart()!=3
                        || editor.getSelectionEnd()!=8 || undo.isEnabled())
                    throw new AssertionError("Theme switch changed editor state");
                if(!java.util.Arrays.equals(lightSvg,Svg.render(board.scene)))throw new AssertionError("SVG changed");
                var dark=Painter.render(board.scene,1);
                for(int row=0;row<light.getHeight();row++)for(int col=0;col<light.getWidth();col++)
                    if(light.getRGB(col,row)!=dark.getRGB(col,row))throw new AssertionError("Export changed");
                var graphics=im.createGraphics();w.printAll(graphics);graphics.dispose();
                try{ImageIO.write(im,"png",new File("build/preview-dark.png"));}
                catch(IOException e){throw new UncheckedIOException(e);}
                var key=KeyStroke.getKeyStroke(KeyEvent.VK_L,InputEvent.CTRL_DOWN_MASK|InputEvent.SHIFT_DOWN_MASK);
                var action=editor.getInputMap(JComponent.WHEN_FOCUSED).get(key);
                editor.getActionMap().get(action).actionPerformed(new ActionEvent(w,0,"theme"));visit(w);
                if(board.theme!=Theme.LIGHT)throw new AssertionError("Light theme");
                editor.replaceSelection("\n".repeat(20000));
                if(!source.equals(editor.content()) || undo.isEnabled())throw new AssertionError("Paste limit");
                Scene s=board.scene;
                var box=s.boxes().stream().filter(b->b.node().kind()==Kind.ACTION).findFirst().orElseThrow();
                var bounds=s.bounds();
                double scale=Math.min(1.25,Math.max(.035,Math.min((board.getWidth()-16)/bounds.getWidth(),
                        (board.getHeight()-16)/bounds.getHeight())));
                int x=(int)(board.getWidth()/2.0+scale*(box.x()-bounds.getCenterX()));
                int y=(int)(board.getHeight()/2.0+scale*(box.y()-bounds.getCenterY()));
                emit(MouseEvent.MOUSE_PRESSED,x,y,1);
                emit(MouseEvent.MOUSE_DRAGGED,x+32,y,0);
                emit(MouseEvent.MOUSE_RELEASED,x+32,y,1);
            });
            await(()->editor.content().contains("@proplantuml v1 xy"));
            SwingUtilities.invokeAndWait(()->undo.doClick(0));
            await(()->board.scene.model().source().text().equals(Workbench.DEMO) && editor.content().equals(Workbench.DEMO));
            SwingUtilities.invokeAndWait(()->redo.doClick(0));
            await(()->board.scene.model().source().text().contains("@proplantuml"));
            SwingUtilities.invokeAndWait(()->{
                editor.selectAll();editor.replaceSelection("@startuml\nstart\n:Шаг;\n");
            });
            await(()->board.notice.contains("Предыдущая"));
            SwingUtilities.invokeAndWait(()->{
                w.toggleTheme();
                if(!board.notice.contains("Предыдущая") || board.theme!=Theme.DARK)
                    throw new AssertionError("Theme lost diagnostic");
                editor.setCaretPosition(editor.content().length());
                editor.replaceSelection("stop\n@enduml\n");
            });
            await(()->board.scene.model().source().text().equals(editor.content()) && board.scene.boxes().size()==3);
            SwingUtilities.invokeAndWait(()->{
                editor.selectAll();editor.replaceSelection(Workbench.BLANK);
            });
            await(()->board.scene.boxes().isEmpty());
            SwingUtilities.invokeAndWait(()->{
                if(returnButton().isVisible())throw new AssertionError("return button on empty document");
            });
            SwingUtilities.invokeAndWait(()->{
                visit(w);board.fit();
                var palette=PaletteChecks.find(w,Palette.class,null);
                var toggle=PaletteChecks.find(w,JButton.class,"Фигуры");
                PaletteChecks.find(palette,JButton.class,"×").doClick(0);
                if(palette.isVisible())throw new AssertionError("close");
                toggle.doClick(0);visit(w);
                PaletteChecks.find(palette,JButton.class,"UML 2.5").doClick(0);visit(w);
                if(PaletteChecks.find(palette,JComponent.class,"provided")==null ||
                        PaletteChecks.find(palette,JComponent.class,"class")!=null)throw new AssertionError("UML 2.5");
                var filter=PaletteChecks.find(palette,JTextField.class,null);
                filter.setText("класс");visit(w);
                var tile=PaletteChecks.find(palette,JComponent.class,"class");
                if(tile==null || tile.getWidth()==0)throw new AssertionError("search");
                tile=verifyFavorites(palette,filter,tile);
                PaletteChecks.move(tile,board,new Point(-9,-12),false);
                PaletteChecks.move(tile,board,new Point(250,220),true);
                if(!editor.content().equals(Workbench.BLANK))throw new AssertionError("cancel");
                board.zoom(1.2);
                PaletteChecks.move(tile,board,new Point(210,160),false);
            });
            await(()->board.scene.boxes().size()==1);
            SwingUtilities.invokeAndWait(()->{
                var p=board.at(new Point(210,160));var box=board.scene.boxes().getFirst();
                if(box.x()!=p.x() || box.y()!=p.y() || !editor.content().contains("Class1"))throw new AssertionError("drop");
                undo.doClick(0);
            });
            await(()->board.scene.boxes().isEmpty() && editor.content().equals(Workbench.BLANK));
            SwingUtilities.invokeAndWait(()->redo.doClick(0));
            await(()->board.scene.boxes().size()==1);
            SwingUtilities.invokeAndWait(()->{
                editor.selectAll();editor.replaceSelection(Workbench.CLASSES);
                var pane=PaletteChecks.find(w,Palette.class,null);
                PaletteChecks.find(pane,JButton.class,"UML").doClick(0);
                visit(w);
            });
            await(()->board.scene.boxes().size()==4);
            SwingUtilities.invokeAndWait(()->{
                board.fit();visit(w);visit(w);
                var im=new BufferedImage(1380,840,BufferedImage.TYPE_INT_RGB);
                var g=im.createGraphics();w.printAll(g);g.dispose();
                try{ImageIO.write(im,"png",new File("build/preview-uml.png"));}
                catch(IOException e){throw new UncheckedIOException(e);}
                try{java.nio.file.Files.writeString(java.nio.file.Path.of("build/classes.puml"),Workbench.CLASSES);
                    java.nio.file.Files.write(java.nio.file.Path.of("build/classes.svg"),Svg.render(board.scene));}
                catch(IOException e){throw new UncheckedIOException(e);}
                var source=PaletteChecks.find(w,JButton.class,"Код");
                source.doClick(0);visit(w);
                if(editor.getParent().getParent().getParent().isVisible())throw new AssertionError("collapse code");
                source.doClick(0);visit(w);
                if(board.getWidth()<400)throw new AssertionError("board width");
            });
            SwingUtilities.invokeAndWait(()->{
                var palette=PaletteChecks.find(w,Palette.class,null);
                if(board.theme.dark)w.toggleTheme();
                PaletteChecks.find(palette,JButton.class,"UML 2.5").doClick(0);preview("uml25");
                editor.selectAll();editor.replaceSelection(Workbench.BPMN);
            });
            await(()->board.scene.model().source().text().equals(Workbench.BPMN));
            SwingUtilities.invokeAndWait(()->{
                var palette=PaletteChecks.find(w,Palette.class,null);
                board.fit();PaletteChecks.find(palette,JButton.class,"BPMN 2.0").doClick(0);preview("bpmn");
                editor.selectAll();editor.replaceSelection(Workbench.K8S);
            });
            await(()->board.scene.model().source().text().equals(Workbench.K8S));
            SwingUtilities.invokeAndWait(()->{
                var palette=PaletteChecks.find(w,Palette.class,null);
                board.fit();PaletteChecks.find(palette,JButton.class,"K8s").doClick(0);preview("k8s");
                editor.selectAll();editor.replaceSelection(Workbench.CLASSES);
            });
            await(()->board.scene.model().source().text().equals(Workbench.CLASSES));
            SwingUtilities.invokeAndWait(()->{
                var palette=PaletteChecks.find(w,Palette.class,null);
                board.fit();
                board.focusLayer(null);
                PaletteChecks.find(w,JButton.class,"Стиль").doClick(0);
                PaletteChecks.find(w,JButton.class,"Стиль").doClick(0);
                board.focusLayer(board.scene.selectable().getLast());
                PaletteChecks.find(w,JButton.class,"Стиль").doClick(0);visit(w);
                var panel=PaletteChecks.find(w,Inspector.class,null);
                if(!panel.isVisible() || palette.isVisible())throw new AssertionError("style switch");
                PaletteChecks.find(panel,JButton.class,"Заливка #CFE5FF").doClick(0);
            });
            await(()->editor.content().contains("#CFE5FF"));
            SwingUtilities.invokeAndWait(()->{
                var panel=PaletteChecks.find(w,Inspector.class,null);
                PaletteChecks.find(panel,JComboBox.class,"Тип линии").setSelectedIndex(2);
            });
            await(()->editor.content().contains("DASHED"));
            SwingUtilities.invokeAndWait(()->{
                preview("style");
                var panel=PaletteChecks.find(w,Inspector.class,null);
                PaletteChecks.find(panel,JButton.class,"На задний план").doClick(0);
            });
            await(()->board.scene.selectable().getFirst().key().equals(board.selectedKey));
            SwingUtilities.invokeAndWait(()->{
                var panel=PaletteChecks.find(w,Inspector.class,null);
                PaletteChecks.find(panel,JList.class,"Уровни").setSelectedIndex(1);
                if(!board.scene.selectable().reversed().get(1).key().equals(board.selectedKey))throw new AssertionError("list");
                undo.doClick(0);
            });
            await(()->board.scene.selectable().getLast().style().fill().equals("#CFE5FF"));
            String sparse="""
                    @startuml
                    allowmixing
                    rectangle "A" as A
                    rectangle "B" as B
                    rectangle "C" as C
                    rectangle "D" as D
                    rectangle "Одиночная фигура" as Isolated
                    ' @proplantuml v1 pos A -70000 0
                    ' @proplantuml v1 pos B 70000 0
                    ' @proplantuml v1 pos C 70300 0
                    ' @proplantuml v1 pos D 70600 0
                    ' @proplantuml v1 pos Isolated 1800 0
                    @enduml
                    """;
            SwingUtilities.invokeAndWait(()->{editor.selectAll();editor.replaceSelection(sparse);});
            await(()->board.scene.model().source().text().equals(sparse));
            SwingUtilities.invokeAndWait(()->{
                board.fit();
                board.zoom(20);
                var button=returnButton();
                if(!button.isVisible())throw new AssertionError("empty space inside sparse model bounds");
                button.doClick(0);
                var center=board.at(new Point(board.getWidth()/2,board.getHeight()/2));
                if(button.isVisible() || center.x()!=70300 || !editor.content().equals(sparse))
                    throw new AssertionError("return to largest nearby group: "+center);
            });
            System.out.println("OK: Swing themes, favorites, tab settings, canvas drag, return to model, undo, redo and recovery");
        }finally{SwingUtilities.invokeAndWait(()->w.shutdown());}
    }

    private static void verifyGrid()throws Exception{
        SwingUtilities.invokeAndWait(()->{
            w=new Workbench(null);
            w.setSize(1380,840);
            visit(w);
            w.page(Workbench.COMPONENT);
        });
        try{
            await(()->board.ready);
            SwingUtilities.invokeAndWait(()->{
                board.ops.shortcut('A');
                if(board.ops.selected().size()!=3)throw new AssertionError("Select all components");
                board.ops.tile();
            });
            await(()->board.ready&&editor.content().contains("@proplantuml v1 pos"));
            SwingUtilities.invokeAndWait(()->{
                var boxes=board.ops.selected();
                if(boxes.size()!=3||boxes.get(0).y()!=boxes.get(1).y()||
                        boxes.get(0).x()!=boxes.get(2).x()||board.scene.overlap())
                    throw new AssertionError("Grid spacing and selection");
                undo.doClick(0);
            });
            await(()->board.ready&&editor.content().equals(Workbench.COMPONENT));
        }finally{SwingUtilities.invokeAndWait(w::shutdown);}
    }

    private static void verifyTabControls(){
        var space=new Workspace(null);
        space.setSize(880,700);
        try{
            var first=space.current();
            for(int i=1;i<6;i++)space.tabs.newPage.doClick(0);
            visit(space);
            var last=space.current();
            if(space.pages().size()!=6||last==first)
                throw new AssertionError("New tab button must add and select a page");
            var viewport=PaletteChecks.find(space.tabs,JViewport.class,null);
            var row=(JPanel)viewport.getView();
            var scrollLeft=PaletteChecks.find(space.tabs,JButton.class,"‹");
            int position=viewport.getViewPosition().x;
            if(row.getComponent(6)!=space.tabs.newPage||position<=0||!scrollLeft.isEnabled())
                throw new AssertionError("Overflow must reveal the new tab and keep the plus after it");
            var fileButton=PaletteChecks.find(space,JButton.class,"Открыть");
            var filePosition=SwingUtilities.convertPoint(fileButton,0,0,space);
            var undoButton=PaletteChecks.find(last.historyBar(),JButton.class,"↶");
            var undoEnd=SwingUtilities.convertPoint(undoButton,undoButton.getWidth(),0,space);
            var tabStart=SwingUtilities.convertPoint(space.tabs,0,0,space);
            if(!SwingUtilities.isDescendingFrom(undoButton,space)||undoEnd.x>tabStart.x)
                throw new AssertionError("Current page history controls must precede the tabs");
            scrollLeft.doClick(0);
            if(viewport.getViewPosition().x>=position||
                    !filePosition.equals(SwingUtilities.convertPoint(fileButton,0,0,space)))
                throw new AssertionError("Scroll must affect tabs only");
            var backgroundClose=PaletteChecks.find((Container)row.getComponent(0),JButton.class,"×");
            backgroundClose.doClick(0);
            if(space.pages().contains(first)||space.current()!=last)
                throw new AssertionError("Closing a background tab changed the active page");
            var activeClose=PaletteChecks.find((Container)row.getComponent(4),JButton.class,"×");
            activeClose.doClick(0);
            if(space.pages().contains(last)||space.current()==null||space.pages().size()!=4)
                throw new AssertionError("Closing the active tab must select a remaining page");
            if(!SwingUtilities.isDescendingFrom(space.current().historyBar(),space)||
                    SwingUtilities.isDescendingFrom(last.historyBar(),space))
                throw new AssertionError("History controls must switch with the active page");
            var keep=space.current();
            space.pin(keep);
            var second=space.pages().getLast();
            space.move(second,0);
            if(space.pageIndex(keep)!=0||space.pageIndex(second)!=1)
                throw new AssertionError("Pinned tabs must stay first");
            space.closeOthers(second);
            if(!space.pages().equals(java.util.List.of(keep,second))||space.current()!=second)
                throw new AssertionError("Close others must retain pinned tabs and the target");
            space.pin(keep);
            space.move(second,0);
            if(space.pageIndex(second)!=0||space.pinned(keep))
                throw new AssertionError("Unpinned tab cannot be moved");
        }finally{for(var page:space.pages())page.shutdown();}
    }

    private static void verifyGuides(){
        for(var guide:SyntaxGuide.values()){
            var scene=guide.scene();
            if(scene.boxes().isEmpty()||scene.edges().isEmpty()||guide.rules.isBlank())
                throw new AssertionError("Missing guide content: "+guide.title);
            var panel=new GuidePanel(guide,Theme.DARK,800);
            var code=PaletteChecks.find(panel,JTextArea.class,"guide-code");
            if(code==null||code.isEditable()||!guide.source.equals(code.getText()))
                throw new AssertionError("Guide must show its own read-only source: "+guide.title);
        }
        System.out.println("OK: "+SyntaxGuide.values().length+" rendered syntax guides");
    }
}
