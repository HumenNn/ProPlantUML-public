package proplantuml.desktop;

import java.nio.file.Path;
import java.util.concurrent.*;
import javax.swing.*;
import proplantuml.storage.FilesLocal;
import proplantuml.layout.Scene;

/** Exercise the platform window peer using the bundled runtime, with synthetic input only. */
public final class DesktopSmoke {
    public static void main(String[] args)throws Exception{
        var done=new CompletableFuture<Void>();
        String source=FilesLocal.open(Path.of("examples/sequence-nested.puml")).text();
        SwingUtilities.invokeLater(()->{
            try{
                var frame=new JFrame("ProPlantUML smoke test");
                var workspace=new Workspace(frame);
                frame.setContentPane(workspace);frame.setSize(1280,800);frame.setVisible(true);
                workspace.addPage(source);
                var timer=new Timer(100,null);
                timer.addActionListener(event->{
                    try{
                        var board=workspace.current().canvas();
                        if(!board.ready)return;
                        if(!frame.isShowing()||!board.isShowing()||board.getWidth()<1||
                            board.scene.boxes().stream().filter(b->b.style()==Scene.Style.FRAGMENT).count()!=4)
                            throw new AssertionError("Native window or sequence frame missing");
                        board.paintImmediately(0,0,board.getWidth(),board.getHeight());
                        timer.stop();
                        for(var w:workspace.pages())w.shutdown();
                        frame.dispose();done.complete(null);
                    }catch(Throwable failure){done.completeExceptionally(failure);}
                });timer.start();
            }catch(Throwable failure){done.completeExceptionally(failure);}
        });
        try{done.get(40,TimeUnit.SECONDS);}
        catch(Exception ex){ex.printStackTrace();System.exit(1);}
        System.out.println("OK: native Swing window and nested Sequence, "+System.getProperty("os.arch"));
    }
}
