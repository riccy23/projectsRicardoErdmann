package de.thm.asc.tiel.interpreter.ast.expr;

import de.thm.asc.tiel.interpreter.ast.Positionable;
import de.thm.asc.tiel.interpreter.scanning.Token;

public sealed abstract class Expr
        implements Positionable<Expr>
        permits AssignExpr, BinaryExpr, CallExpr, LiteralExpr, LogicalExpr, UnaryExpr, VariableExpr {

    private Token.Position position;

    @Override
    public Expr withPosition(Token.Position position) {
        this.position = position;

        return this;
    }

    @Override
    public Token.Position getPosition() {
        return position;
    }

    public abstract <R> R accept(ExprVisitor<R> visitor);
}
