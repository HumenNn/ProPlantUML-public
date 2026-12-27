package proplantuml.activity;

import proplantuml.activity.Model.*;
import java.util.*;
import static proplantuml.activity.Model.State.*;

/** Constructors and diagnostics shared by the grammar readers. */
final class ParseNodes {
    private ParseNodes(){}
    static Problem bad(State s,Line l,String message) { return new Problem(s,l.index(),message); }
    static Node simple(Kind k,Line l,String label,String a,String b) {
        return new Node(k,l.index(),l.index(),-1,label,a,b,List.of(),List.of());
    }
    static String optional(String label) { return label==null ? "" : label.strip(); }
    static String required(String value,Line l) {
        if (value.isBlank()) throw bad(INVALID,l,"Пустая подпись");
        return value.strip();
    }

}
