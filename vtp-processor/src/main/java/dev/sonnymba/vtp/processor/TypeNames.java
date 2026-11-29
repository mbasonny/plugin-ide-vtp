package dev.sonnymba.vtp.processor;

import java.util.stream.Collectors;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.ArrayType;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.PrimitiveType;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.type.TypeVariable;
import javax.lang.model.type.WildcardType;
import javax.lang.model.util.SimpleTypeVisitor14;

/** Renders a {@link TypeMirror} as source code, without type-use annotations. */
final class TypeNames {

    private TypeNames() {
    }

    static String render(TypeMirror type) {
        return type.accept(new SimpleTypeVisitor14<String, Void>() {
            @Override
            protected String defaultAction(TypeMirror t, Void unused) {
                return t.toString();
            }

            @Override
            public String visitPrimitive(PrimitiveType t, Void unused) {
                return t.getKind().name().toLowerCase(java.util.Locale.ROOT);
            }

            @Override
            public String visitArray(ArrayType t, Void unused) {
                return render(t.getComponentType()) + "[]";
            }

            @Override
            public String visitDeclared(DeclaredType t, Void unused) {
                String name = ((TypeElement) t.asElement()).getQualifiedName().toString();
                if (t.getTypeArguments().isEmpty()) {
                    return name;
                }
                return name + t.getTypeArguments().stream().map(TypeNames::render).collect(Collectors.joining(", ", "<", ">"));
            }

            @Override
            public String visitWildcard(WildcardType t, Void unused) {
                if (t.getExtendsBound() != null) {
                    return "? extends " + render(t.getExtendsBound());
                }
                if (t.getSuperBound() != null) {
                    return "? super " + render(t.getSuperBound());
                }
                return "?";
            }

            @Override
            public String visitTypeVariable(TypeVariable t, Void unused) {
                return t.asElement().getSimpleName().toString();
            }
        }, null);
    }
}
