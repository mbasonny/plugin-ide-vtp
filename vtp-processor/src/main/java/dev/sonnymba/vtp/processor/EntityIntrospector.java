package dev.sonnymba.vtp.processor;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.ElementFilter;
import javax.lang.model.util.Elements;

/** Builds an {@link EntityModel} from a javac {@link TypeElement}. */
final class EntityIntrospector {

    static final String SENSITIVE = "dev.sonnymba.vtp.annotations.VtpSensitive";
    static final String PROTECTED = "dev.sonnymba.vtp.annotations.VtpProtected";

    private final Elements elements;
    private final SecurityPolicy policy;

    EntityIntrospector(Elements elements, SecurityPolicy policy) {
        this.elements = elements;
        this.policy = policy;
    }

    EntityModel introspect(TypeElement type) {
        Deque<TypeElement> hierarchy = new ArrayDeque<>();
        TypeElement current = type;
        while (current != null && !current.getQualifiedName().contentEquals("java.lang.Object")) {
            hierarchy.push(current);
            TypeMirror superclass = current.getSuperclass();
            current = superclass.getKind() == TypeKind.DECLARED
                    ? (TypeElement) ((DeclaredType) superclass).asElement()
                    : null;
        }
        List<ExecutableElement> methods = ElementFilter.methodsIn(elements.getAllMembers(type));
        Set<String> seen = new LinkedHashSet<>();
        List<EntityProperty> properties = new ArrayList<>();
        for (TypeElement level : hierarchy) {
            for (VariableElement field : ElementFilter.fieldsIn(level.getEnclosedElements())) {
                if (field.getModifiers().contains(Modifier.STATIC) || !seen.add(field.getSimpleName().toString())) {
                    continue;
                }
                properties.add(property(field, methods));
            }
        }
        boolean instantiable = !type.getModifiers().contains(Modifier.ABSTRACT)
                && ElementFilter.constructorsIn(type.getEnclosedElements()).stream()
                .anyMatch(c -> c.getParameters().isEmpty() && c.getModifiers().contains(Modifier.PUBLIC));
        String pkg = elements.getPackageOf(type).getQualifiedName().toString();
        return new EntityModel(type.getSimpleName().toString(), pkg, properties, instantiable);
    }

    private EntityProperty property(VariableElement field, List<ExecutableElement> methods) {
        String name = field.getSimpleName().toString();
        TypeMirror type = field.asType();
        String capitalized = Character.toUpperCase(name.charAt(0)) + name.substring(1);
        boolean isBoolean = type.getKind() == TypeKind.BOOLEAN;
        String getter = findMethod(methods, isBoolean ? "is" + capitalized : "get" + capitalized, 0);
        if (getter == null && isBoolean) {
            getter = findMethod(methods, "get" + capitalized, 0);
        }
        String setter = findMethod(methods, "set" + capitalized, 1);
        boolean sensitive = hasAnnotation(field, SENSITIVE) || policy.isBlacklisted(name);
        boolean readOnly = hasAnnotation(field, PROTECTED) || policy.isProtected(name);
        List<String> constraints = new ArrayList<>();
        for (AnnotationMirror mirror : field.getAnnotationMirrors()) {
            String annotation = ((TypeElement) mirror.getAnnotationType().asElement()).getQualifiedName().toString();
            if (annotation.startsWith("jakarta.validation.constraints.") || annotation.startsWith("javax.validation.constraints.")) {
                constraints.add(mirror.toString());
            }
        }
        return new EntityProperty(name, TypeNames.render(type), type.getKind().isPrimitive(), getter, setter,
                sensitive, readOnly, constraints);
    }

    private static String findMethod(List<ExecutableElement> methods, String name, int arity) {
        return methods.stream()
                .filter(m -> m.getKind() == ElementKind.METHOD)
                .filter(m -> m.getSimpleName().contentEquals(name))
                .filter(m -> m.getParameters().size() == arity)
                .filter(m -> m.getModifiers().contains(Modifier.PUBLIC) && !m.getModifiers().contains(Modifier.STATIC))
                .findFirst()
                .map(m -> m.getSimpleName().toString())
                .orElse(null);
    }

    static boolean hasAnnotation(Element element, String qualifiedName) {
        return element.getAnnotationMirrors().stream()
                .anyMatch(m -> ((TypeElement) m.getAnnotationType().asElement()).getQualifiedName().contentEquals(qualifiedName));
    }
}
