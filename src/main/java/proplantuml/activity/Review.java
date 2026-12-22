package proplantuml.activity;

import java.util.*;
import java.util.regex.*;
import proplantuml.activity.Model.*;
import proplantuml.layout.Scene;
import proplantuml.layout.Scene.Box;
import static proplantuml.activity.Review.Type.*;
import static proplantuml.activity.ReviewExample.*;
import static proplantuml.activity.Review.Rule.*;
import static proplantuml.activity.Review.Level.*;

/** Pure diagnostics over a bounded parser snapshot. No I/O or interpretation of directives. */
public final class Review {
    public enum Type {
        AUTO("Auto","Авто","Определяет тип по структуре диаграммы и выбирает правила проверки."),
        ACT("Activity Diagram","Диаграмма деятельности","Показывает шаги процесса, условия, циклы и параллельные ветки."),
        SEQ("Sequence Diagram","Диаграмма последовательности","Показывает порядок сообщений между участниками."),
        BPMN("BPMN 2.0","Диаграмма бизнес-процесса","Показывает события, задачи, шлюзы и потоки процесса в нотации BPMN."),
        CLASSES("Class Diagram","Диаграмма классов","Показывает классы, их атрибуты, операции и связи."),
        COMPONENTS("Component Diagram","Диаграмма компонентов","Показывает компоненты системы, их интерфейсы и зависимости."),
        STATES("State Machine Diagram","Диаграмма состояний","Показывает состояния объекта и переходы между ними."),
        USE("Use Case Diagram","Диаграмма вариантов использования","Показывает, какие цели акторы достигают с помощью системы."),
        FREE("General Rules","Общие правила","Проверяет читаемость и оформление без правил конкретной нотации.");

        private final String label;
        private final String russianName;
        private final String description;
        Type(String label,String russianName,String description){
            this.label=label;this.russianName=russianName;this.description=description;
        }
        @Override public String toString(){return label;}
        public String tooltip(){return russianName+" — "+description;}
    }
    public enum Rule {
        CORE("Синтаксис и нотация"), REPLY("Парность запросов и ответов"), ASYNC("Ждать ответ на асинхронный вызов"),
        FAILURE("Обработка ошибок"), TIME("Таймауты"), HTTP("HTTP"), OWNER("Исполнители"),
        STYLE("Оформление"), GEOMETRY("Пересечения"), ISLAND("Связность"), NAMES("Названия"), BRANCH("Альтернативы");
        final String name;
        Rule(String name){this.name=name;}
        public String toString(){return name;}
    }
    public enum Level { ERROR, WARN, TIP }
    public record Issue(int row,Level level,Rule rule,String hint,ReviewExample example){}
    public record Report(Type type,List<Issue> issues){}
    private final List<Issue> issues=new ArrayList<>();
    private void add(int row,Level level,Rule rule,ReviewExample example,String hint){
        if(issues.size()<12000)issues.add(new Issue(row,level,rule,hint,example));
    }
    private static Type detect(Model m){
        if(m.profile()==Profile.SEQUENCE)return SEQ;
        if(m.profile()==Profile.ACTIVITY)return ACT;
        var votes=new EnumMap<Type,Integer>(Type.class);
        for(Node n:m.graph())if(n.endpoint()){
            Stencil s=Stencil.of(n.b());
            Type t=switch(s.group){
                case EVENTS,TASKS,GATES,POOLS -> BPMN;
                default -> switch(s){
                    case CLASS,ABSTRACT_CLASS,ENUM,INTERFACE -> CLASSES;
                    case COMPONENT -> COMPONENTS;
                    case USECASE -> USE;
                    case STATE,COMPOSITE_STATE,CHOICE,HISTORY,DEEP_HISTORY -> STATES;
                    default -> FREE;
                };
            };
            if(t!=FREE)votes.merge(t,1,Integer::sum);
        }
        return votes.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(FREE);
    }
    private Report finish(Type type){
        issues.sort(Comparator.comparing(Issue::level).thenComparingInt(Issue::row));
        return new Report(type,List.copyOf(issues));
    }
    public static Report check(Scene scene,Type requested){
        var r=new Review();
        Model m=scene.model();
        Type auto=detect(m),t=requested==AUTO?auto:requested;
        if(t!=FREE && t!=auto)r.add(0,WARN,CORE,DIAGRAM_TYPE,"По структуре — "+auto+". Проверьте выбранный тип.");
        if(t==SEQ && auto==SEQ)r.sequence(m);
        if(t==ACT && auto==ACT)r.activity(m);
        if(m.profile()==Profile.COMPONENT)r.graph(scene,t);
        r.common(scene);
        return r.finish(t);
    }
    public static Report invalid(String text,Problem p,Type requested){
        var r=new Review();
        if(p.state==State.BLOCKED){
            r.add(p.row,ERROR,CORE,LIMIT,"Защита. "+p.getMessage());
            return r.finish(requested);
        }
        var lines=text.lines().limit(20000).map(String::strip).toList();
        Type t=requested;
        if(t==AUTO)for(String line:lines){
            if(line.startsWith("'")||line.startsWith("@")||line.isEmpty())continue;
            if(line.startsWith(":")||line.equals("start")||line.startsWith("|"))t=ACT;
            else if(line.startsWith("participant ")||line.startsWith("actor ")||line.contains("->"))t=SEQ;
            else if(line.startsWith("class "))t=CLASSES;
            else if(line.contains("<<start_"))t=BPMN;
            if(t!=AUTO)break;
        }
        var example=ReviewExample.syntax(t);
        if(t==ACT&&p.getMessage().contains("while"))example=LOOP;
        else if(t==ACT&&p.getMessage().contains("if"))example=ACTIVITY_BRANCH;
        else if(t==ACT&&p.getMessage().contains("fork"))example=FORK;
        r.add(p.row,p.state==State.UNSUPPORTED?WARN:ERROR,CORE,example,
            (p.state==State.UNSUPPORTED?"Ограничение редактора. ":"Синтаксис. ")+p.getMessage());
        if(t==SEQ){
            var stack=new ArrayDeque<Integer>();var alternatives=new HashSet<Integer>();
            for(int i=0;i<lines.size();i++){
                String word=lines.get(i).split("\\s",2)[0];
                if(Set.of("alt","opt","loop","par","group","critical","break").contains(word))stack.push(i);
                if(word.equals("else")&&!stack.isEmpty())alternatives.add(stack.peek());
                if(word.equals("end")){
                    if(stack.isEmpty())r.add(i,ERROR,CORE,FRAGMENT_END,"Удалите лишний end или откройте фрагмент.");
                    else {int start=stack.pop();if(lines.get(start).startsWith("alt ")&&!alternatives.contains(start))
                        r.add(start,WARN,BRANCH,ALTERNATIVES,"Добавьте else или используйте opt для одного сценария.");}
                }
            }
            for(int row:stack)r.add(row,ERROR,CORE,FRAGMENT_END,"Закройте фрагмент оператором end.");
        }
        if(t==ACT){
            if(!lines.contains("start"))r.add(0,ERROR,CORE,ACTIVITY_SYNTAX,"Перед действиями добавьте start.");
            if(!lines.contains("stop"))r.add(Math.max(0,lines.size()-1),WARN,CORE,ACTIVITY_SYNTAX,"Завершите путь оператором stop.");
        }
        return r.finish(t);
    }
    private void activity(Model m){
        boolean lane=false,missing=false;
        for(Line line:m.lines()){
            if(line.lane())lane=true;
            if(!lane&&!missing&&line.code().startsWith(":")){add(line.index(),TIP,OWNER,ACTIVITY_OWNER,"Укажите исполнителя через |Роль| перед действием.");missing=true;}
        }
        for(Node n:m.all()){
            int i=n.line();
            if(n.kind()==Kind.IF||n.kind()==Kind.WHILE){
                if(n.a().isBlank()||n.b().isBlank())add(i,WARN,BRANCH,ACTIVITY_BRANCH,"Подпишите оба выхода, например (да) и (нет).");
                else if(n.a().equalsIgnoreCase(n.b()))add(i,WARN,BRANCH,ACTIVITY_BRANCH,"Различите условия выхода по веткам.");
                if(n.left().isEmpty())add(i,WARN,BRANCH,ACTIVITY_BRANCH,"Проверьте пустую ветку или добавьте действие.");
                if(n.kind()==Kind.WHILE && Set.of("true","да","истина","1=1").contains(n.label().toLowerCase(Locale.ROOT)))
                    add(i,WARN,BRANCH,LOOP,"Возможен бесконечный цикл. Укажите изменяемое условие выхода.");
            }
            if(n.kind()==Kind.FORK&&(n.left().isEmpty()||n.right().isEmpty()))add(i,WARN,BRANCH,FORK,"Добавьте действие в каждую параллельную ветку.");
        }
    }
    private record Pair(String from,String to){}
    private static final Pattern CODE=Pattern.compile("^(?:HTTP(?:/[0-9.]+)?\\s+)?([1-5]\\d\\d)\\b");
    private static final Pattern METHOD=Pattern.compile("^(GET|HEAD|POST|DELETE|PUT|PATCH|OPTIONS)\\b");
    private static HashMap<Pair,Deque<Node>> copyCalls(Map<Pair,Deque<Node>> calls){
        var result=new HashMap<Pair,Deque<Node>>();
        calls.forEach((pair,stack)->{if(!stack.isEmpty())result.put(pair,new ArrayDeque<>(stack));});
        return result;
    }
    // Merge at the end of each fragment instead of enumerating all execution paths.
    private final class Branches {
        final Node head;
        final HashMap<Pair,Deque<Node>> before;
        final HashMap<Pair,Deque<Node>> merged=new HashMap<>();
        final Set<Integer> answered=new HashSet<>();
        final Set<String> guards=new HashSet<>();
        int count,marker;
        Branches(Node n,Map<Pair,Deque<Node>> calls){
            head=n;before=copyCalls(calls);marker=n.line();guard(n);
        }
        void guard(Node n){
            if(n.label().isBlank()&&!head.a().equals("par"))add(n.line(),TIP,BRANCH,ALTERNATIVES,"Подпишите условие фрагмента.");
            if(!n.label().isBlank()&&!guards.add(n.label().toLowerCase(Locale.ROOT)))
                add(n.line(),WARN,BRANCH,ALTERNATIVES,"Повторяется условие ветки. Уточните различие сценариев.");
        }
        void collect(Map<Pair,Deque<Node>> current,Node delimiter,boolean empty){
            count++;
            if(empty)add(marker,WARN,BRANCH,ALTERNATIVES,"Пустая ветка. Добавьте сообщение или удалите ветку.");
            marker=delimiter.line();
            boolean parallel=head.a().equals("par");
            for(var entry:before.entrySet()){
                var q=current.get(entry.getKey());
                var pending=new HashSet<Integer>();
                if(q!=null)for(var n:q)pending.add(n.line());
                for(var call:entry.getValue())if(!pending.contains(call.line())){
                    if(!answered.add(call.line())&&parallel)
                        add(call.line(),WARN,REPLY,ONE_REPLY,"Проверьте повторный ответ на один вызов в параллельных ветках.");
                }
            }
            current.forEach((key,q)->{
                if(q.isEmpty())return;
                var dest=merged.computeIfAbsent(key,k->new ArrayDeque<>());
                if(parallel){
                    for(var call:q)if(call.line()>head.line())dest.addLast(call);
                }else if(q.size()>dest.size()){dest.clear();dest.addAll(q);}
            });
        }
        HashMap<Pair,Deque<Node>> finish(){
            if(count==1&&head.a().equals("alt"))add(head.line(),WARN,BRANCH,ALTERNATIVES,"Добавьте else или используйте opt для одного сценария.");
            if(count==1&&head.a().equals("par"))add(head.line(),TIP,BRANCH,PARALLEL_MESSAGES,"Добавьте параллельную ветку через else.");
            if(head.a().equals("par")){
                before.forEach((key,q)->{
                    for(var call:q)if(!answered.contains(call.line()))merged.computeIfAbsent(key,k->new ArrayDeque<>()).addLast(call);
                });
            }else if(!head.a().equals("alt")||count==1){
                before.forEach((key,q)->{if(!merged.containsKey(key)||merged.get(key).size()<q.size())merged.put(key,q);});
            }
            return merged;
        }
    }
    private void sequence(Model m){
        var calls=new HashMap<Pair,Deque<Node>>();
        var frames=new ArrayDeque<Branches>();
        var aliases=new HashSet<String>();
        var used=new HashSet<String>();
        boolean error=false,timeout=false;
        int first=-1;Kind previous=null;
        for(Node n:m.roots()){
            boolean empty=previous==Kind.FRAGMENT||previous==Kind.OPERAND;
            previous=n.kind();
            if(n.kind()==Kind.FRAGMENT)frames.push(new Branches(n,calls));
            if(n.kind()==Kind.OPERAND||n.kind()==Kind.END){
                var scope=frames.peek();scope.collect(calls,n,empty);
                if(n.kind()==Kind.OPERAND){scope.guard(n);calls=copyCalls(scope.before);}
                else calls=frames.pop().finish();
            }
            if(n.endpoint()&&!aliases.add(n.a().toLowerCase(Locale.ROOT)))add(n.line(),WARN,NAMES,ALIASES,"Алиасы отличаются только регистром. Уточните имя участника.");
            String s=n.label().toUpperCase(Locale.ROOT);
            timeout|=s.contains("TIMEOUT")||s.contains("ТАЙМАУТ")||s.contains("TIME OUT");
            if(!n.relation()){
                if(n.kind()==Kind.OPERAND||n.kind()==Kind.FRAGMENT)error|=s.contains("ОШИБ")||s.contains("ERROR");
                continue;
            }
            used.add(n.a());used.add(n.b());
            String arrow=n.arrow(m);
            Matcher code=CODE.matcher(s),method=METHOD.matcher(s);
            int status=code.find()?Integer.parseInt(code.group(1)):0;
            error|=status>=400||s.contains("ERROR")||s.contains("ОШИБ");
            var dash=m.line(n.line()).style(Appearance.Part.FLOW).dash();
            if(arrow.equals("-->")&&dash==Appearance.Dash.SOLID||!arrow.equals("-->")&&dash!=Appearance.Dash.SOLID&&dash!=Appearance.Dash.AUTO)
                add(n.line(),WARN,STYLE,SEQUENCE_LINE_STYLE,"Тип линии не совпадает с сообщением. Выберите автоматический стиль.");
            if(s.isBlank())add(n.line(),TIP,NAMES,MESSAGE_LABEL,"Подпишите сообщение или укажите операцию.");
            if(arrow.equals("-->")){
                if(method.find())add(n.line(),WARN,HTTP,PAIR,"HTTP-метод на ответе. Для запроса используйте ->.");
                var q=calls.get(new Pair(n.b(),n.a()));
                if(q==null||q.isEmpty())add(n.line(),WARN,REPLY,PAIR,"Ответ без открытого вызова. Проверьте направление и тип стрелки.");
                else {
                    String req=(status>=100&&status<200?q.peek():q.pop()).label().toUpperCase(Locale.ROOT);
                    if(status==201&&(req.startsWith("GET ")||req.startsWith("HEAD ")||req.startsWith("DELETE ")))
                        add(n.line(),WARN,HTTP,HTTP_STATUS,"Проверьте 201 Created для этого метода. Для чтения обычно 200.");
                }
            }else{
                if(status!=0)add(n.line(),WARN,HTTP,PAIR,"Для HTTP-ответа используйте обратную стрелку -->.");
                if(arrow.equals("->>")){
                    if(method.find())add(n.line(),TIP,HTTP,PAIR,"Проверьте асинхронность HTTP-вызова. Синхронный обозначается ->.");
                    continue;
                }
                if(first<0)first=n.line();
                calls.computeIfAbsent(new Pair(n.a(),n.b()),k->new ArrayDeque<>()).push(n);
            }
        }
        for(Node n:m.roots()){
            if(n.endpoint()&&!used.contains(n.a()))add(n.line(),WARN,ISLAND,UNUSED_PARTICIPANT,"Участник не используется. Добавьте сообщение или удалите участника.");
            if(n.relation()&&n.arrow(m).equals("->>")&&m.roots().stream().noneMatch(b->b.line()>n.line()&&b.kind()==Kind.MESSAGE&&b.a().equals(n.b())&&b.b().equals(n.a())))
                add(n.line(),TIP,ASYNC,ASYNC_ACK,"Если нужно подтверждение события, покажите обратное сообщение.");
        }
        for(var q:calls.values())for(Node n:q)add(n.line(),WARN,REPLY,PAIR,"Не найден ответ. Добавьте обратное --> или укажите ->> для отправки без ожидания.");
        if(first>=0&&!error)add(first,WARN,FAILURE,FAILURE_PATH,"Уточните сценарий ошибки, например ответ 4xx или 5xx.");
        if(first>=0&&!timeout)add(first,TIP,TIME,TIMEOUT,"Укажите таймаут внешнего вызова и действие при его истечении.");
    }
    private static Set<String> reach(Map<String,List<String>> graph,Collection<String> starts){
        var seen=new HashSet<String>();
        var next=new ArrayDeque<>(starts);
        while(!next.isEmpty()){
            String id=next.pop();
            if(seen.add(id))next.addAll(graph.getOrDefault(id,List.of()));
        }
        return seen;
    }
    private static boolean boundary(String s){
        return s.startsWith("boundary_")||Set.of("catch_error","catch_escalation","catch_compensate").contains(s);
    }
    private void graph(Scene scene,Type t){
        Model m=scene.model();
        var boxes=new HashMap<String,Box>();
        var pools=new HashMap<String,String>();
        var out=new HashMap<String,List<String>>();
        var in=new HashMap<String,Integer>();
        var parents=new HashMap<String,List<String>>();
        var neighbours=new HashMap<String,List<String>>();
        var starts=new HashSet<String>();
        var guards=new HashMap<String,Set<String>>();
        var dependencies=new HashMap<String,List<String>>();
        for(Box b:scene.boxes())if(b.node().kind()==Kind.COMPONENT)boxes.put(b.node().a(),b);
        if(t==BPMN)for(Box b:boxes.values()){
            String id=b.node().a();
            if(b.node().b().startsWith("start_"))starts.add(id);
            if(Set.of("pool","pool_vertical","black_box").contains(b.node().b())){
                pools.put(id,id);
                for(Box c:boxes.values())if(b.rect().contains(c.x(),c.y()))pools.put(c.node().a(),id);
            }
        }
        for(Node n:m.graph())if(n.relation()){
            String a=n.a(),b=n.b(),arrow=n.arrow(m);
            neighbours.computeIfAbsent(a,x->new ArrayList<>()).add(b);
            neighbours.computeIfAbsent(b,x->new ArrayList<>()).add(a);
            if(arrow.equals("--|>")&&t!=FREE){
                if(reach(parents,List.of(b)).contains(a))add(n.line(),ERROR,CORE,INHERITANCE,"Цикл наследования. Удалите замыкающее обобщение или замените его ассоциацией.");
                parents.computeIfAbsent(a,x->new ArrayList<>()).add(b);
                if(t==CLASSES&&boxes.get(b).stencil()==Stencil.INTERFACE&&boxes.get(a).stencil()==Stencil.CLASS)
                    add(n.line(),WARN,CORE,IMPLEMENTS,"Для реализации интерфейса классом используйте ..|>.");
            }
            if(t==CLASSES&&arrow.equals("..|>")&&boxes.get(b).stencil()!=Stencil.INTERFACE)
                add(n.line(),TIP,CORE,IMPLEMENTS,"Проверьте цель реализации. Для наследования класса используйте --|>.");
            if(t==USE&&n.label().contains("include")){
                if(reach(dependencies,List.of(b)).contains(a))add(n.line(),ERROR,CORE,USE_CASE,"Цикл include. Уберите зависимость от самого себя.");
                dependencies.computeIfAbsent(a,x->new ArrayList<>()).add(b);
            }
            if(t==USE&&(n.label().contains("include")||n.label().contains("extend"))){
                if(boxes.get(a).stencil()!=Stencil.USECASE||boxes.get(b).stencil()!=Stencil.USECASE)
                    add(n.line(),ERROR,CORE,USE_CASE,"Свяжите include/extend только между вариантами использования.");
                if(!arrow.equals("..>"))add(n.line(),WARN,CORE,USE_CASE,"Покажите зависимость пунктиром ..>.");
            }
            if(t==BPMN){
                boolean known=pools.containsKey(a)&&pools.containsKey(b);
                boolean same=known&&pools.get(a).equals(pools.get(b));
                if(arrow.equals("o..>")){
                    if(same)add(n.line(),WARN,CORE,SEQUENCE_FLOW,"Похоже, Message Flow внутри пула. Используйте поток управления -->.");
                    if(boxes.get(a).stencil().group==Stencil.Group.GATES||boxes.get(b).stencil().group==Stencil.Group.GATES)
                        add(n.line(),ERROR,CORE,MESSAGE_FLOW,"Перенесите Message Flow со шлюза на участника, событие или задачу.");
                    continue;
                }
                if(arrow.contains("."))continue;
                if(boxes.get(a).stencil().group==Stencil.Group.GATES){
                    var labels=guards.computeIfAbsent(a,k->new HashSet<>());
                    if(!labels.add(n.label().toLowerCase(Locale.ROOT))&&!n.label().isEmpty())
                        add(n.line(),WARN,BRANCH,BPMN_BRANCH,"Совпадают подписи исходящих потоков. Проверьте условия.");
                }
                if(boxes.get(a).stencil()==Stencil.EVENT_BASED||boxes.get(a).stencil()==Stencil.PARALLEL_EVENT){
                    if(!b.isEmpty()&&boxes.get(b).stencil()!=Stencil.RECEIVE_TASK&&!boxes.get(b).node().b().startsWith("catch_"))
                        add(n.line(),WARN,BRANCH,EVENT_GATEWAY,"После событийного шлюза укажите ожидающее событие или задачу получения.");
                }
                if(known&&!same)add(n.line(),WARN,CORE,MESSAGE_FLOW,"Поток выходит за границу пула. Проверьте пул и замените межпуловую связь на o..>.");
                if(!arrow.endsWith(">"))add(n.line(),WARN,CORE,SEQUENCE_FLOW,"Укажите направление потока через -->.");
            }
            out.computeIfAbsent(a,x->new ArrayList<>()).add(b);
            in.merge(b,1,Integer::sum);
        }
        var visited=new HashSet<String>();
        for(Node n:m.graph())if(n.endpoint()&&neighbours.containsKey(n.a())&&!visited.contains(n.a())){
            if(!visited.isEmpty())add(n.line(),TIP,ISLAND,CONNECT_GROUP,"Отдельная группа. Проверьте, нужна ли связь с основной схемой.");
            visited.addAll(reach(neighbours,List.of(n.a())));
        }
        var accessible=reach(out,starts);
        for(Box b:boxes.values()){
            Node n=b.node();String id=n.a(),key=n.b();int row=n.line();
            int from=in.getOrDefault(id,0),to=out.getOrDefault(id,List.of()).size();
            if(t==STATES&&key.equals("final")&&to>0)add(row,ERROR,CORE,STATE_PATH,"Удалите исходящий переход из конечного состояния.");
            if(t==STATES&&key.equals("initial")&&(from>0||to!=1))add(row,ERROR,CORE,STATE_PATH,"У начального псевдосостояния должен быть один выход и ни одного входа.");
            if(t==STATES&&key.equals("choice")&&to<2)add(row,WARN,BRANCH,STATE_CHOICE,"Проверьте выбор. Покажите варианты исходящих переходов.");
            if(t!=BPMN)continue;
            if((key.equals("exclusive")||key.equals("inclusive"))&&to>1&&guards.getOrDefault(id,Set.of()).contains(""))
                add(row,TIP,BRANCH,BPMN_BRANCH,"Подпишите условия выхода или укажите поток по умолчанию.");
            if((key.equals("event_based")||key.equals("parallel_event"))&&to<2)
                add(row,ERROR,CORE,EVENT_GATEWAY,"Событийный шлюз требует минимум два исходящих потока.");
            if(key.startsWith("start_")&&to==0)add(row,WARN,ISLAND,PROCESS_PATH,"У старта нет продолжения. Добавьте исходящий поток.");
            if(key.startsWith("end_")&&from==0)add(row,WARN,ISLAND,PROCESS_PATH,"Завершение без входящего потока. Подключите предшествующий шаг.");
            if(key.startsWith("start_")&&from>0)add(row,ERROR,CORE,PROCESS_PATH,"Уберите входящий поток управления у старта.");
            if(key.startsWith("end_")){
                if(to>0)add(row,ERROR,CORE,PROCESS_PATH,"Уберите исходящий поток управления у завершения.");
                if(!starts.isEmpty()&&!accessible.contains(id))add(row,WARN,ISLAND,PROCESS_PATH,"Не найден путь от старта к завершению. Проверьте направление потоков.");
            }
            if(b.stencil().group==Stencil.Group.GATES&&(from==0||to==0||from==1&&to==1))
                add(row,WARN,BRANCH,BPMN_BRANCH,"Проверьте шлюз. Добавьте разветвление или объединение потоков.");
            if(b.stencil().group==Stencil.Group.TASKS&&(from==0||to==0))
                add(row,WARN,ISLAND,PROCESS_PATH,"У задачи нет "+(from==0?"входящего":"исходящего")+" потока. Проверьте связь -->.");
            if(boundary(key)){
                if(from>0)add(row,ERROR,CORE,BOUNDARY_EVENT,"Уберите входящий поток управления у граничного события.");
                if(boxes.values().stream().noneMatch(c->c.stencil().group==Stencil.Group.TASKS&&c.rect().intersects(b.rect())&&!c.rect().contains(b.rect())))
                    add(row,WARN,GEOMETRY,BOUNDARY_EVENT,"Поместите граничное событие на контур задачи.");
            }
        }
    }
    private void common(Scene scene){
        var labels=new HashSet<List<String>>();
        var styles=new HashMap<String,Appearance>();
        for(var l:scene.selectable()){
            var n=l.node();
            int row=l.key().row();
            var style=l.style().level(null);
            if(style.size()>0&&style.size()<11)add(row,TIP,STYLE,FONT,"Для чтения увеличьте размер шрифта до 11 или больше.");
            if(n==null)continue;
            String key=n.kind()==Kind.COMPONENT||n.kind()==Kind.PARTICIPANT?n.b():n.kind().name();
            if(n.label().length()>90)add(row,TIP,STYLE,SHORT_LABEL,"Сократите подпись или вынесите детали в комментарий.");
            if(n.endpoint()&&!labels.add(List.of(key,n.label().strip().toLowerCase(Locale.ROOT))))
                add(row,WARN,NAMES,DUPLICATE,"Похожее название уже есть. Проверьте регистр и дублирование объектов.");
            var other=styles.putIfAbsent(key,style);
            if(other!=null&&!style.equals(other))add(row,TIP,STYLE,MATCH_STYLE,"Проверьте отличие стиля от первого объекта такого типа.");
        }
        var boxes=scene.boxes().stream().filter(b->!b.auxiliary()&&!b.overlay()&&!boundary(b.node().b())).toList();
        for(int i=0;i<boxes.size();i++){
            Box b=boxes.get(i);var rect=b.rect();
            for(int j=0;j<i;j++)if(rect.intersects(boxes.get(j).rect())){
                add(b.node().line(),WARN,GEOMETRY,OVERLAP,"Перекрытие со строкой "+(boxes.get(j).node().line()+1)+". Раздвиньте объекты.");break;
            }
        }
        int budget=3_000_000;
        for(var edge:scene.edges()){
            var path=edge.path();
            for(Box b:boxes){
                if(edge.relation()!=null&&(b.node().a().equals(edge.relation().a())||b.node().a().equals(edge.relation().b())))continue;
                var r=b.rect();r.setRect(r.getX()+3,r.getY()+3,r.getWidth()-6,r.getHeight()-6);
                if(r.contains(path.getFirst().x(),path.getFirst().y())||r.contains(path.getLast().x(),path.getLast().y()))continue;
                boolean hit=false;
                for(int i=1;i<path.size();i++){
                    if(--budget<0){add(0,TIP,GEOMETRY,CROSSING_LIMIT,"Достигнут лимит проверки пересечений.");return;}
                    var a=path.get(i-1);var c=path.get(i);
                    if(r.intersectsLine(a.x(),a.y(),c.x(),c.y())){hit=true;break;}
                }
                if(hit){add(edge.key().row(),WARN,GEOMETRY,CROSSING,"Линия проходит через объект строки "+(b.node().line()+1)+". Переместите объект или измените маршрут.");break;}
            }
        }
    }
}
