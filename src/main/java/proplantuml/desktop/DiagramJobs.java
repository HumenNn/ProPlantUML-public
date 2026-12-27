package proplantuml.desktop;

import java.util.concurrent.Future;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.swing.SwingUtilities;

/** Owns background calculations for a single tab. The controller checks revision on delivery. */
final class DiagramJobs {
    private final ScheduledThreadPoolExecutor worker=
            new ScheduledThreadPoolExecutor(1,Thread.ofPlatform().daemon().factory());

    DiagramJobs(){worker.setRemoveOnCancelPolicy(true);}

    boolean closed(){return worker.isShutdown();}

    Future<?> submit(Runnable calculation){return worker.submit(calculation);}

    <T> Future<?> calculate(Supplier<T> calculation,Consumer<T> success,Consumer<RuntimeException> failure){
        return submit(()->{
            try{
                T result=calculation.get();
                SwingUtilities.invokeLater(()->{if(!closed())success.accept(result);});
            }catch(RuntimeException error){
                SwingUtilities.invokeLater(()->{if(!closed())failure.accept(error);});
            }
        });
    }

    void close(){worker.shutdownNow();}
}
