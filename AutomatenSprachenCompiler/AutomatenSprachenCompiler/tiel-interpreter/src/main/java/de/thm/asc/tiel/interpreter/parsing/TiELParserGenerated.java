package de.thm.asc.tiel.interpreter.parsing;

import de.thm.asc.generators.parsing.generator.ParserSpecification;
import de.thm.asc.generators.parsing.parser.ll1.LL1Automaton;
import de.thm.asc.tiel.interpreter.ast.expr.*;
import de.thm.asc.tiel.interpreter.ast.stmt.*;
import de.thm.asc.tiel.interpreter.backend.common.TiELValue;
import de.thm.asc.tiel.interpreter.error.ParsingError;
import de.thm.asc.tiel.interpreter.scanning.Token;
import de.thm.asc.tiel.interpreter.scanning.TokenType;
import de.thm.asc.tiel.interpreter.util.LazyValue;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import static de.thm.asc.tiel.interpreter.scanning.TokenType.*;

public class TiELParserGenerated {

    interface UnfinishedExpression extends Function<Expr, Expr> {
        static UnfinishedExpression identity() {
            return e -> e;
        }

        static UnfinishedExpression of(Function<Expr, Expr> f) {
            return f::apply;
        }

        static UnfinishedExpression chain(Function<Expr, Expr> cons, UnfinishedExpression tail) {
            return UnfinishedExpression.of(l -> tail.apply(cons.apply(l)));
        }
    }

    private static <T> List<T> cons(T head, List<T> tail) {
        var list = new ArrayList<T>();
        list.add(head);
        list.addAll(tail);
        return list;
    }


    static ParserSpecification specification() {
        // TODO (Aufgabe 2): Implement the rest of the TiEL grammar in LL1 form. See ParserExample.java for an example.
        //TIPP: Links vom dem "=" muss immer ein VariableExpr stehen kein IDENT
        var parser = new ParserSpecification.Builder(TokenType.class);

        // ---------- Non-terminals ----------
        var program = parser.nonTerminal("program"); //this is our starsymbol

        var statementList = parser.nonTerminal("statementList");
        var statement = parser.nonTerminal("statement");

        var ifStmt = parser.nonTerminal("ifStmt");
        var elifElseOpt = parser.nonTerminal("ElifElseOpt");
        var elifList = parser.nonTerminal("ElifList");
        var optElse = parser.nonTerminal("optElse");
        var elifStmt = parser.nonTerminal("ElifStmt");
        var elseStmt = parser.nonTerminal("ElseStmt");

        var returnStmt = parser.nonTerminal("ReturnStmt");
        var optReturn  = parser.nonTerminal("optReturn");
        
        var whileStmt = parser.nonTerminal("WhileStmt");
        var expressionStmt = parser.nonTerminal("ExpressionStmt");
        var blockStmt = parser.nonTerminal("BlockStmt");
        var varDeclStmt = parser.nonTerminal("VarDeclStmt");
        var functionDeclStmt =  parser.nonTerminal("FunctionDeclStmt");

        var optParameters = parser.nonTerminal("optParameters");
        var parameters = parser.nonTerminal("parameters");
        var identTail = parser.nonTerminal("identTail");
        var expression = parser.nonTerminal("expression");

        var assignment = parser.nonTerminal("assignment");
        var assignTail = parser.nonTerminal("assignTail");

        var or = parser.nonTerminal("or");
        var orTail = parser.nonTerminal("orTail");

        var and = parser.nonTerminal("and");
        var andTail = parser.nonTerminal("andTail");

        var equality = parser.nonTerminal("equality");
        var equalityTail = parser.nonTerminal("equalityTail");

        var comparison = parser.nonTerminal("comparison");
        var comparisonTail = parser.nonTerminal("comparisonTail");

        var term = parser.nonTerminal("term");
        var termTail = parser.nonTerminal("termTail");

        var factor = parser.nonTerminal("factor");
        var factorTail = parser.nonTerminal("factorTail");

        var unary = parser.nonTerminal("unary");

        var call = parser.nonTerminal("call");

        var argList = parser.nonTerminal("argList");
        var optArg = parser.nonTerminal("optArg");
        var arguments = parser.nonTerminal("arguments");
        var argTail = parser.nonTerminal("argTail");

        var primary = parser.nonTerminal("primary");



        // ---------- Start symbol ---------- 
        parser.startSymbol(program);

        program.produces(statementList, EOF).withSemantic($ -> $.get(0));

        statementList.produces(statement, statementList).withSemantic($ -> cons($.get(0), $.get(1)));
        statementList.produces().withSemantic($ -> new ArrayList<Stmt>());

        statement.produces(ifStmt).withSemantic($ -> $.get(0));
        statement.produces(returnStmt).withSemantic($ -> $.get(0));
        statement.produces(whileStmt).withSemantic($ -> $.get(0));
        statement.produces(expressionStmt).withSemantic($ -> $.get(0));
        statement.produces(blockStmt).withSemantic($ -> $.get(0));
        statement.produces(varDeclStmt).withSemantic($ -> $.get(0));
        statement.produces(functionDeclStmt).withSemantic($ -> $.get(0));

        ifStmt.produces(IF, expression, blockStmt, elifElseOpt).withSemantic($ -> new IfStmt($.get(1), $.get(2), $.get(3)));
        /*
        Hier haben wir einen kleinen "hack" angewendet, denn ifStmt braucht als elseBranch ein einzelnes Stmt oder null.
        Elif existiert nicht als eigener AST-Knoten, stattdessen bauen wir aus den elif-Teilen eine verschachtelte IfStmt-Kette.
        Daher liefert elifList eine Funktion (Stmt -> Stmt), die einen elseBranch dranhängt und die fertige Kette zurückgibt.
        optElse liefert den else-Block (BlockStmt) oder null. Wir wenden ihn auf die elif-Funktion an.

        Veranschaulichung:
        if A {S1;}
        elif B {S2;}
        elif C {S3;}
        else {S4;} <-- das ist das optElse, welches am Ende Stmt oder null ist

        elifChain beschreibt am Ende die Verkettung mehrerer IfStmt mit optionalem Else-Teil welches als ein einziges Stmt zurückgegeben wird.

        Apply macht dann:
        ifStmt(B, BlockStmt({S2;}), ifStmt(C, BlockStmt({S3;}, BlockStmt({S4;})))

        Und oben ganz oben im ifStmt entsteht dann das:
        ifStmt(A, BlockStmt{S1;}, ifStmt(B, BlockStmt({S2;}), ifStmt(C, BlockStmt({S3;}, BlockStmt({S4;}))))
        */
        elifElseOpt.produces(elifList, optElse).withSemantic($ -> {
            Function<Stmt, Stmt> elifChain = (Function<Stmt, Stmt>) $.get(0); //Elif-Kette 
            Stmt elseBranch = (Stmt) $.get(1); //Else-Teil
            return elifChain.apply(elseBranch); //fertigen Else-Teil für das ifStmt zusammenbauen
        });

        /*
        Gleiches Problem wie oben: else-Teil im ifStmt muss ein einzelnes Stmt sein und keine Liste von Stmt.
        Deshlab muss zuerst diese beliebge Anzahl an elifs (also Elif-Liste) an den fertigen else-Teil gehängt werden, welcher
        als ein einzelnes Stmt behandelt wird.
        */
        elifList.produces(elifStmt, elifList).withSemantic($ -> {
            Function<Stmt,Stmt> head = (Function<Stmt,Stmt>) $.get(0); //ein elif was zb am Anfang steht (Referenz-Elif)
            Function<Stmt,Stmt> tail = (Function<Stmt,Stmt>) $.get(1); //beliebig viele elifs, die noch angehängt werden können

            return (Function<Stmt,Stmt>) (elsePart -> head.apply(tail.apply(elsePart))); //erstmal die ganzen elifs verketten und den fertigen else-Teil in den Tail einstecken
                                                                                        // und dann diesen fertigen Teil wird dann der head umgewickelt also an das "Referenz-Elif"
        });

        elifList.produces().withSemantic($ -> (Function<Stmt, Stmt>) (x -> x)); //gibt durch die Identitätsfunktion einfach nur den unveränderten else-Teil zurück
        
        elifStmt.produces(ELIF, expression, blockStmt).withSemantic($ -> {
            Expr condition = (Expr) $.get(1);
            BlockStmt blockStatement = (BlockStmt) $.get(2);

            /*
            Da es keine Elif-Knoten gibt wird ein Elif aus einem ifStmt gebaut, der aber auch wieder einen
            else-Teil benötigt.
            */
            return (Function<Stmt, Stmt>) (elsePart -> new IfStmt(condition, blockStatement, elsePart));
        });
        
        optElse.produces(elseStmt).withSemantic($ -> $.get(0));
        optElse.produces().withSemantic($ -> null);

        elseStmt.produces(ELSE, blockStmt).withSemantic($ -> $.get(1));

        returnStmt.produces(RETURN, optReturn, SEMICOLON).withSemantic($ -> new ReturnStmt($.get(1)));
        optReturn.produces(expression).withSemantic($ -> $.get(0));
        optReturn.produces().withSemantic($ -> null);

        whileStmt.produces(WHILE, expression, blockStmt).withSemantic($ -> new WhileStmt($.get(1), $.get(2)));

        expressionStmt.produces(expression, SEMICOLON).withSemantic($ -> new ExpressionStmt($.get(0)));

        blockStmt.produces(LEFT_BRACE, statementList, RIGHT_BRACE).withSemantic($ -> new BlockStmt($.get(1)));

        varDeclStmt.produces(VAR, IDENTIFIER, EQUAL, expression, SEMICOLON).withSemantic($ -> new VarDeclStmt($.get(1), $.get(3)));

        functionDeclStmt.produces(FUN, IDENTIFIER, LEFT_PAREN, optParameters, RIGHT_PAREN, blockStmt).withSemantic($ -> new FunctionDeclStmt($.get(1), $.get(3), $.get(5)));

        optParameters.produces(parameters).withSemantic($ -> $.get(0));
        optParameters.produces().withSemantic($ -> new ArrayList<String>()); //das ist eine Liste von String, weil parameter ja einfach nur identifier sind
        parameters.produces(IDENTIFIER, identTail).withSemantic($ -> cons($.get(0), $.get(1)));
        identTail.produces(COMMA, IDENTIFIER, identTail).withSemantic($ -> cons($.get(1), $.get(2)));
        identTail.produces().withSemantic($ -> new ArrayList<String>());

        expression.produces(assignment).withSemantic($ -> $.get(0));

        //$.get(1) ruft die Funktion aus assignTail auf mit $.get(0) als Argument, also mit dem was links von dem '=' steht
        assignment.produces(or, assignTail).withSemantic($ -> ((UnfinishedExpression) $.get(1)).apply($.get(0))); //TODO: has to be casted to Expr ???
        /* 
        assignTail: falls ein = kommt, liefere eine Funktion (Expr -> Expr), die später den linken Ausdruck bekommt,
        prüft ob er eine Variable ist und dann AssignExpr baut, sonst ParsingError.
        */ 
        assignTail.produces(EQUAL, assignment).withSemantic($ -> {
            Expr assignValue = $.get(1);

            //of verpackt Function<Expr, Expr> und wandelt es zu UnfinishedExpression um
            return UnfinishedExpression.of(leftSide -> {
                if (leftSide instanceof VariableExpr varExpr){
                    return new AssignExpr(varExpr.name, assignValue);
                }
                throw new ParsingError("SYNTAXERROR: left side is not an VariableExpression!", leftSide.getPosition());
            });
        });
        assignTail.produces().withSemantic($ -> UnfinishedExpression.identity());

        or.produces(and, orTail).withSemantic($ -> ((UnfinishedExpression) $.get(1)).apply($.get(0))); //TODO: has to be casted to Expr ???
        orTail.produces(OR, and, orTail).withSemantic($ -> UnfinishedExpression.chain(
            leftSide -> new LogicalExpr(leftSide, LogicalExpr.Operator.OR, $.get(1)), $.get(2)
        ));
        orTail.produces().withSemantic($ -> UnfinishedExpression.identity());

        and.produces(equality, andTail).withSemantic($ -> ((UnfinishedExpression) $.get(1)).apply($.get(0))); //TODO: has to be casted to Expr ???
        andTail.produces(AND, equality, andTail).withSemantic($ -> UnfinishedExpression.chain(
            leftSide -> new LogicalExpr(leftSide, LogicalExpr.Operator.AND, $.get(1)), $.get(2)
        ));
        andTail.produces().withSemantic($ -> UnfinishedExpression.identity());

        equality.produces(comparison, equalityTail).withSemantic($ -> ((UnfinishedExpression) $.get(1)).apply($.get(0))); //TODO: has to be casted to Expr ???
        equalityTail.produces(EQUAL_EQUAL, comparison, equalityTail).withSemantic($ -> UnfinishedExpression.chain(
            leftSide -> new BinaryExpr(leftSide, BinaryExpr.Operator.EQ, $.get(1)), $.get(2)
        ));
        equalityTail.produces(NOT_EQUAL, comparison, equalityTail).withSemantic($ -> UnfinishedExpression.chain(
            leftSide -> new BinaryExpr(leftSide, BinaryExpr.Operator.NEQ, $.get(1)), $.get(2)
        ));
        equalityTail.produces().withSemantic($ -> UnfinishedExpression.identity());

        comparison.produces(term, comparisonTail).withSemantic($ -> ((UnfinishedExpression) $.get(1)).apply($.get(0))); //TODO: has to be casted to Expr ???
        comparisonTail.produces(LESS, term, comparisonTail).withSemantic($ -> UnfinishedExpression.chain(
            leftSide -> new BinaryExpr(leftSide, BinaryExpr.Operator.LT, $.get(1)), $.get(2)
        ));
        comparisonTail.produces(LESS_EQUAL, term, comparisonTail).withSemantic($ -> UnfinishedExpression.chain(
            leftSide -> new BinaryExpr(leftSide, BinaryExpr.Operator.LE, $.get(1)), $.get(2)
        ));
        comparisonTail.produces(GREATER, term, comparisonTail).withSemantic($ -> UnfinishedExpression.chain(
            leftSide -> new BinaryExpr(leftSide, BinaryExpr.Operator.GT, $.get(1)), $.get(2)
        ));
        comparisonTail.produces(GREATER_EQUAL, term, comparisonTail).withSemantic($ -> UnfinishedExpression.chain(
            leftSide -> new BinaryExpr(leftSide, BinaryExpr.Operator.GE, $.get(1)), $.get(2)
        ));
        comparisonTail.produces().withSemantic($ -> UnfinishedExpression.identity());

        term.produces(factor, termTail).withSemantic($ -> ((UnfinishedExpression) $.get(1)).apply($.get(0))); //TODO: has to be casted to Expr ???
        termTail.produces(MINUS, factor, termTail).withSemantic($ -> UnfinishedExpression.chain(
            leftSide -> new BinaryExpr(leftSide, BinaryExpr.Operator.SUB, $.get(1)), $.get(2)
        ));
        termTail.produces(PLUS, factor, termTail).withSemantic($ -> UnfinishedExpression.chain(
            leftSide -> new BinaryExpr(leftSide, BinaryExpr.Operator.ADD, $.get(1)), $.get(2)
        ));
        termTail.produces().withSemantic($ -> UnfinishedExpression.identity());

        factor.produces(unary, factorTail).withSemantic($ -> ((UnfinishedExpression) $.get(1)).apply($.get(0))); //TODO: has to be casted to Expr ???
        factorTail.produces(SLASH, unary, factorTail).withSemantic($ -> UnfinishedExpression.chain(
            leftSide -> new BinaryExpr(leftSide, BinaryExpr.Operator.DIV, $.get(1)), $.get(2)
        ));
         factorTail.produces(STAR, unary, factorTail).withSemantic($ -> UnfinishedExpression.chain(
            leftSide -> new BinaryExpr(leftSide, BinaryExpr.Operator.MUL, $.get(1)), $.get(2)
        ));
        factorTail.produces().withSemantic($ -> UnfinishedExpression.identity());

        unary.produces(NOT, unary).withSemantic($ -> new UnaryExpr(UnaryExpr.Operator.NOT, $.get(1)));
        unary.produces(MINUS, unary).withSemantic($ -> new UnaryExpr(UnaryExpr.Operator.MINUS, $.get(1)));
        unary.produces(call).withSemantic($ -> $.get(0));

        //TODO: bei Problemen Cast anwenden
        call.produces(primary, argList).withSemantic($ -> ((UnfinishedExpression) $.get(1)).apply($.get(0))); //TODO: has to be casted to Expr ???);
        argList.produces(LEFT_PAREN, optArg, RIGHT_PAREN, argList).withSemantic($ -> {

            return UnfinishedExpression.chain(leftSide -> new CallExpr(leftSide, $.get(1)), $.get(3));
        });
        argList.produces().withSemantic($ -> UnfinishedExpression.identity());
        optArg.produces(arguments).withSemantic($ -> $.get(0));
        optArg.produces().withSemantic($ -> new ArrayList<Expr>());
        arguments.produces(expression, argTail).withSemantic($ -> cons($.get(0), $.get(1)));
        argTail.produces(COMMA, expression, argTail).withSemantic($ -> cons($.get(1), $.get(2)));
        argTail.produces().withSemantic($ -> new ArrayList<Expr>());

        primary.produces(FALSE).withSemantic($ -> new LiteralExpr(TiELValue.FALSE));
        primary.produces(TRUE).withSemantic($ -> new LiteralExpr(TiELValue.TRUE));
        primary.produces(NIL).withSemantic($ -> new LiteralExpr(TiELValue.NIL));
        primary.produces(NUMBER).withSemantic($ -> new LiteralExpr(new TiELValue.TNumber($.get(0))));
        primary.produces(STRING).withSemantic($ -> new LiteralExpr(new TiELValue.TString($.get(0))));
        primary.produces(IDENTIFIER).withSemantic($ -> new VariableExpr($.get(0)));
        primary.produces(LEFT_PAREN, expression, RIGHT_PAREN).withSemantic($ -> $.get(1));

        return parser.getSpecification();
    }

    public static class LL1TiELParser implements TiELParser {
        public final ParserSpecification specification;
        public final LL1Automaton automaton;

        LL1TiELParser(ParserSpecification specification) {
            this.specification = specification;
            this.automaton = specification.getParser();
        }
        
        @Override
        public List<Stmt> parse(List<Token> tokens) {
            var parseResult = automaton.parse(tokens);

            if (parseResult.derivationTree().isEmpty()) {
                throw ((LL1Automaton.StateRecording.ErrorAction) parseResult.recording().getStates().getLast().action()).error();
            }

            return parseResult.derivationTree()
                    .map(tree -> ((List<Stmt>) specification.generateAst(tree.getRoot())))
                    .orElse(null);
        }
    }

    public static LazyValue<LL1TiELParser> PARSER = new LazyValue<>(() -> new LL1TiELParser(specification()));
}
