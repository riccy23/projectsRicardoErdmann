package de.thm.asc.tiel.interpreter.backend.codegeneration;

import de.thm.asc.teir.StackInstruction;
import de.thm.asc.tiel.interpreter.ast.expr.*;
import de.thm.asc.tiel.interpreter.ast.stmt.*;
import de.thm.asc.tiel.interpreter.backend.common.TiELValue;

import static de.thm.asc.tiel.interpreter.scanning.TokenType.MINUS;

import java.util.ArrayList;
import java.util.List;
import java.util.Stack;

import com.apple.laf.resources.aqua;

public class CodeGenerator {

    static class StatefulGenerator {

        private final List<StackInstruction> buffer = new ArrayList<>();
        private static int labelCounter = 0;

        void append(StackInstruction... instructions) {
            this.buffer.addAll(List.of(instructions));
        }

        String getNewLabel() {
            return "L" + (labelCounter++);
        }
    }

    static void generate(Expr expr, StatefulGenerator state) {
        /* TODO (Aufgabe 3): Implement code generation for all expression types */
        switch (expr) {
            case LiteralExpr litExpr -> state.append(new StackInstruction.PushC(litExpr.value));

            case VariableExpr varExpr -> state.append(new StackInstruction.PushVar(varExpr.name));

            case BinaryExpr binExpr -> { // 1 + 2
                generate(binExpr.left, state);
                generate(binExpr.right, state);
                
                state.append(
                    switch(binExpr.operator) {
                        case ADD -> new StackInstruction.Add();
                        case SUB -> new StackInstruction.Sub();
                        case MUL -> new StackInstruction.Mul();
                        case DIV -> new StackInstruction.Div();
                        case EQ -> new StackInstruction.EQ();
                        case NEQ -> new StackInstruction.NE();
                        case LT -> new StackInstruction.LT();
                        case LE -> new StackInstruction.LE();
                        case GT -> new StackInstruction.GT();
                        case GE -> new StackInstruction.GE();
                    }
                );
            }

            case AssignExpr assignExpr -> {
                generate(assignExpr.value, state);
                state.append(new StackInstruction.Dup());
                state.append(new StackInstruction.SetVar(assignExpr.name));
            }

            case CallExpr callExpr -> {
                for (var arg : callExpr.arguments) {
                    generate(arg, state);
                }
                generate(callExpr.callee, state);
                state.append(new StackInstruction.Call());
            }

            /*
            --> (-5) + 6
            
            pushc 0
            pushc 5
            sub    --> ergibt -5
            pushc 6
            add 
            --------------

            "!true"

            pushc true
            jmpiftruthy L0 --> truthy ist ein Ausdruck solange er nicht 0, false oder nil ist
            pushc true
            jmp L1
            L0:
            pushc false
            L1: --> marks the end of the evaluation
            
            */

            case UnaryExpr unExpr -> { // -5 , !true

                switch(unExpr.operator) {
                    case MINUS -> {
                        state.append(new StackInstruction.PushC(new TiELValue.TNumber(0)));
                        generate(unExpr.right, state);
                        state.append(new StackInstruction.Sub());
                    }

                    case NOT -> {
                        String truthyLabel = state.getNewLabel();
                        String endLabel = state.getNewLabel();

                        generate(unExpr.right, state);
                        state.append(new StackInstruction.JmpIfTruthy(truthyLabel));
                        state.append(new StackInstruction.PushC(new TiELValue.TBoolean(true)));
                        state.append(new StackInstruction.Jmp(endLabel));
                        state.append(new StackInstruction.Label(truthyLabel));
                        state.append(new StackInstruction.PushC(new TiELValue.TBoolean(false)));
                        state.append(new StackInstruction.Label(endLabel));
                    }
                }
            }

            /*
            SHORT CIRCUIT
            true OR false --> true

            pushc true      [true] logExpr.left
            dup             [true, true]
            jmpiftruthy L0: [true]

            pop             []

            pushc false     [false] logExpr.right

            L0: [true]

            --------------------

            false OR true --> true

            pushc false      [false] logExpr.left
            dup             [false, false]
            jmpiftruthy L0: [false]

            pop             []

            pushc true     [true] logExpr.right

            L0: [true]

            ------------
            SHORT CIRCUIT
            false AND true --> false

            pushc false     [false] logExpr.left
            dup             [false, false]
            jmpiffalsy L0:  [false]

            pop             []

            pushc true      [true] logExpr.right

            L0: [false]

            ----------------

            true AND false --> false

            pushc true      [true] logExpr.left
            dup             [true, true]
            jmpiffalsy L0:  [true]

            pop             []

            pushc false     [false] logExpr.right

            L0: [false]
            */
            case LogicalExpr logExpr -> {
                switch(logExpr.operator) {
                    
                    case OR -> {
                        String endLabel = state.getNewLabel();

                        generate(logExpr.left, state);
                        state.append(new StackInstruction.Dup());
                        state.append(new StackInstruction.JmpIfTruthy(endLabel));
                        state.append(new StackInstruction.Pop());
                        generate(logExpr.right, state);
                        state.append(new StackInstruction.Label(endLabel));
                    }

                    case AND -> {
                        String endLabel = state.getNewLabel();

                        generate(logExpr.left, state);
                        state.append(new StackInstruction.Dup());
                        state.append(new StackInstruction.JmpIfFalsy(endLabel));
                        state.append(new StackInstruction.Pop());
                        generate(logExpr.right, state);
                        state.append(new StackInstruction.Label(endLabel));
                    }
                }
            }

            default -> state.append(new StackInstruction.TiELInterpretedExpressionFallback(expr));
        }
    }

    static void generate(Stmt stmt, StatefulGenerator state) {
        /* TODO (Bonusaufgabe): Implement code generation for all statement types */

        switch (stmt) {
            case ExpressionStmt expressionStmt -> {
                generate(expressionStmt.expression, state);
                state.append(new StackInstruction.Pop());
            }

            /*
            BLOCKSTMT {
            Stmt
            Stmt
            Stmt
            ...
            }
            */

            case BlockStmt blockStmt -> {
                state.append(new StackInstruction.OpenFrame());

                for (var statement : blockStmt.statements) {
                    generate(statement, state);
                }

                state.append(new StackInstruction.CloseFrame());
            }

            /*
            fun f(x,y,z){...}
            */

            case FunctionDeclStmt funcDeclStmt -> {
                String function  = state.getNewLabel();

                state.append(new StackInstruction.CreateClosure(function));
                state.append(new StackInstruction.CreateVar(funcDeclStmt.name));
                state.append(new StackInstruction.SetVar(funcDeclStmt.name));
                state.append(new StackInstruction.PushC(new TiELValue.TNil())); //<-- is needed because e.g ExpressionStmt always pop due to that whitout the nil it could be that the stack is underflowing ==> crash!!
                
                String endLabel = state.getNewLabel();
                state.append(new StackInstruction.Jmp(endLabel));

                //implementiation of function
                state.append(new StackInstruction.Label(function));
                state.append(new StackInstruction.OpenFrame());

                for (var param : funcDeclStmt.params) {
                    state.append(new StackInstruction.CreateVar(param));
                    state.append(new StackInstruction.SetVar(param));
                }

                for (var statement : funcDeclStmt.body.statements) {
                    generate(statement, state);
                }

                state.append(new StackInstruction.CloseFrame());
                state.append(new StackInstruction.Return());
                
                state.append(new StackInstruction.Label(endLabel));
            }

            /*
            if (x > 5) { y = 10; } else { y = 20; }

            pushvar x
            pushc 5
            gt
            jmpiffalsy L0

            // Then-Block
            pushc 10
            dup
            setvar y
            pop

            jmp L1

            //Else-Block
            L0:
            pushc 20
            dup
            setvar y
            pop

            L1:
            pushc nil
            */
            case IfStmt ifStmt -> {
                String elseLabel = state.getNewLabel();
                String  endLabel = state.getNewLabel();


                generate(ifStmt.condition, state);
                state.append(new StackInstruction.JmpIfFalsy(elseLabel));
                
                generate(ifStmt.thenBranch, state);
                
                state.append(new StackInstruction.Jmp(endLabel));

                state.append(new StackInstruction.Label(elseLabel));
                if (ifStmt.elseBranch != null) {
                    generate(ifStmt.elseBranch, state);
                }

                state.append(new StackInstruction.Label(endLabel));
                state.append(new StackInstruction.PushC(new TiELValue.TNil()));
            }

            /*
            return x + 5;

            pushvar x
            pushc 5
            add

            return
            */
            case ReturnStmt retStmt -> {
                generate(retStmt.value, state);
                state.append(new StackInstruction.Return());
            }

            /*
            var x = 10;

            pushc 10
            createvar x
            setvar x
            pushc nil
            */

            case VarDeclStmt varDeclStmt -> {
                generate(varDeclStmt.initializer, state);
                state.append(new StackInstruction.CreateVar(varDeclStmt.name));
                state.append(new StackInstruction.SetVar(varDeclStmt.name));
                state.append(new StackInstruction.PushC(new TiELValue.TNil()));
            }

            /*
            while (x < 10) { x = x + 1; }

            L0:
            pushvar x
            pushc 10
            lt
            jmpiffalsy L1

            //main body
            pushvar x
            pushc 1
            add
            dup
            setvar x
            pop

            jmp L0

            L1:
            pushc nil
            */
            case WhileStmt whileStmt -> {
                String loopHead = state.getNewLabel();
                String endLabel = state.getNewLabel();

                state.append(new StackInstruction.Label(loopHead));
                
                generate(whileStmt.condition, state);
                state.append(new StackInstruction.JmpIfFalsy(endLabel));

                generate(whileStmt.body, state);

                state.append(new StackInstruction.Jmp(loopHead));
            
                state.append(new StackInstruction.Label(endLabel));
                state.append(new StackInstruction.PushC(new TiELValue.TNil()));
            }

            default -> state.append(new StackInstruction.TiELInterpretedStatementFallback(stmt));
        }
    }

    public static List<StackInstruction> generate(List<Stmt> program) {
        var state = new StatefulGenerator();

        for (var s : program) {
            generate(s, state);
        }

        return state.buffer;
    }
}
