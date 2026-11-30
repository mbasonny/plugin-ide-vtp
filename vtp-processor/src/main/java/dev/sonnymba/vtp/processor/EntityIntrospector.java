package dev.sonnymba.vtp.processor;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.AnnotationValue;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.ArrayType;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.ExecutableType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.type.WildcardType;
import javax.lang.model.util.ElementFilter;
import javax.lang.model.util.Elements;
import javax.lang.model.util.Types;

/** Builds an {@link EntityModel} from a javac {@link TypeElement}. */
final class EntityIntrospector {

    static final String SENSITIVE = "dev.sonnymba.vtp.annotations.VtpSensitive";
    static final String PROTECTED = "dev.sonnymba.vtp.annotations.VtpProtected";

    private final Elements elements;
    private final Types types;
    private final SecurityPolicy policy;
    private final Predicate<TypeElement> isEntity;

    EntityIntrospector(Elements elements, Types types, SecurityPolicy policy, Predicate<TypeElement> isEntity) {
        this.elements = elements;
        this.types = types;
        this.policy = policy;
        this.isEntity = isEntity;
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
        DeclaredType owner = (DeclaredType) type.asType();
        boolean record = type.getKind() == ElementKind.RECORD;
        List<ExecutableElement> methods = ElementFilter.methodsIn(elements.getAllMembers(type));
        Set<String> seen = new LinkedHashSet<>();
        List<EntityProperty> properties = new ArrayList<>();
        for (TypeElement level : hierarchy) {
            for (VariableElement field : ElementFilter.fieldsIn(level.getEnclosedElements())) {
                if (field.getModifiers().contains(Modifier.STATIC) || !seen.add(field.getSimpleName().toString())) {
                    continue;
                }
                properties.add(property(owner, level, field, methods, record));
            }
        }
        boolean instantiable = !record && !type.getModifiers().contains(Modifier.ABSTRACT)
                && ElementFilter.constructorsIn(type.getEnclosedElements()).stream()
                .anyMatch(c -> c.getParameters().isEmpty() && c.getModifiers().contains(Modifier.PUBLIC)
                        && (elements.getOrigin(c) != Elements.Origin.MANDATED || lombokKeepsDefaultConstructor(type)));
        boolean mutable = !record && !hasAnnotation(type, "lombok.Value");
        String pkg = elements.getPackageOf(type).getQualifiedName().toString();
        return new EntityModel(type.getSimpleName().toString(), pkg, properties, instantiable, mutable);
    }

    /**
     * javac adds an implicit no-arg constructor that Lombok removes when it generates another
     * one: when VTP runs before Lombok, that constructor must not be trusted.
     */
    private static boolean lombokKeepsDefaultConstructor(TypeElement type) {
        if (hasAnnotation(type, "lombok.NoArgsConstructor")) {
            return true;
        }
        for (String generator : List.of("lombok.Value", "lombok.AllArgsConstructor", "lombok.RequiredArgsConstructor", "lombok.Builder")) {
            if (hasAnnotation(type, generator)) {
                return false;
            }
        }
        // @Data adds a required-args constructor, which is the no-arg one without final fields
        return !hasAnnotation(type, "lombok.Data") || ElementFilter.fieldsIn(type.getEnclosedElements()).stream()
                .noneMatch(f -> f.getModifiers().contains(Modifier.FINAL) && !f.getModifiers().contains(Modifier.STATIC));
    }

    private EntityProperty property(DeclaredType owner, TypeElement level, VariableElement field,
                                    List<ExecutableElement> methods, boolean record) {
        String name = field.getSimpleName().toString();
        TypeMirror fieldType = memberType(owner, field);
        String capitalized = Character.toUpperCase(name.charAt(0)) + name.substring(1);
        boolean primitiveBoolean = fieldType.getKind() == TypeKind.BOOLEAN;
        boolean booleanType = primitiveBoolean || isType(fieldType, "java.lang.Boolean");

        List<String> getterNames = new ArrayList<>();
        if (record) {
            getterNames.add(name);
        }
        if (primitiveBoolean && name.length() > 2 && name.startsWith("is") && Character.isUpperCase(name.charAt(2))) {
            getterNames.add(name); // boolean isActif -> isActif()
        }
        if (booleanType) {
            getterNames.add("is" + capitalized);
        }
        getterNames.add("get" + capitalized);

        ExecutableElement getter = getterNames.stream().map(n -> findMethod(methods, n, 0)).filter(m -> m != null).findFirst().orElse(null);
        TypeMirror componentType = fieldType;
        boolean optionalGetter = false;
        String getterName;
        if (getter != null) {
            getterName = getter.getSimpleName().toString();
            TypeMirror returned = ((ExecutableType) types.asMemberOf(owner, getter)).getReturnType();
            Optional<TypeMirror> wrapped = optionalArgument(returned);
            if (wrapped.isPresent() && !types.isSameType(returned, fieldType)
                    && types.isSameType(wrapped.get(), boxed(fieldType))) {
                optionalGetter = true; // Optional<String> getSurnom() over a String field
            } else {
                componentType = returned;
            }
        } else {
            // Lombok may not have run yet (processor ordering): trust its naming convention.
            getterName = lombok(level, field, "lombok.Getter") ? lombokGetter(name, primitiveBoolean) : null;
        }

        String setter = null;
        if (!record) {
            String setterName = primitiveBoolean && name.length() > 2 && name.startsWith("is") && Character.isUpperCase(name.charAt(2))
                    ? "set" + name.substring(2) : "set" + capitalized;
            ExecutableElement method = findMethod(methods, setterName, 1);
            if (method != null) {
                TypeMirror parameter = ((ExecutableType) types.asMemberOf(owner, method)).getParameterTypes().get(0);
                setter = types.isAssignable(componentType, parameter) ? setterName : null;
            } else if (!field.getModifiers().contains(Modifier.FINAL) && lombok(level, field, "lombok.Setter")) {
                setter = setterName;
            }
        }

        boolean sensitive = hasAnnotation(field, SENSITIVE) || policy.isBlacklisted(name);
        boolean readOnly = hasAnnotation(field, PROTECTED) || policy.isProtected(name);
        List<String> constraints = new ArrayList<>();
        for (AnnotationMirror mirror : field.getAnnotationMirrors()) {
            String annotation = qualifiedName(mirror);
            if (annotation.startsWith("jakarta.validation.constraints.") || annotation.startsWith("javax.validation.constraints.")) {
                constraints.add(mirror.toString());
            }
        }
        EntityProperty.Association association = EntityProperty.Association.NONE;
        String target = navigableType(componentType);
        TypeElement entity = entityOf(componentType);
        if (entity != null) {
            association = EntityProperty.Association.ONE;
            target = entity.getQualifiedName().toString();
        } else if (componentType instanceof DeclaredType declared) {
            TypeElement element = (TypeElement) declared.asElement();
            List<TypeElement> arguments = declared.getTypeArguments().stream().map(this::entityOf).filter(e -> e != null).toList();
            if (!arguments.isEmpty()) {
                boolean collection = types.isAssignable(types.erasure(declared),
                        types.erasure(elements.getTypeElement("java.util.Collection").asType()))
                        && declared.getTypeArguments().size() == 1;
                association = collection ? EntityProperty.Association.MANY : EntityProperty.Association.UNSUPPORTED;
                target = arguments.get(0).getQualifiedName().toString();
            } else if (element.getQualifiedName().toString().startsWith("java.")) {
                target = null;
            }
        } else if (componentType instanceof ArrayType array && entityOf(array.getComponentType()) != null) {
            association = EntityProperty.Association.UNSUPPORTED;
            target = entityOf(array.getComponentType()).getQualifiedName().toString();
        }
        return new EntityProperty(name, TypeNames.render(componentType), componentType.getKind().isPrimitive(), getterName, setter,
                sensitive, readOnly, constraints, association, target, optionalGetter);
    }

    /** Field type seen from the entity, so that {@code ID id} of {@code BaseEntity<Long>} becomes {@code Long}. */
    private TypeMirror memberType(DeclaredType owner, Element member) {
        try {
            return types.asMemberOf(owner, member);
        } catch (IllegalArgumentException notAMember) {
            return member.asType();
        }
    }

    private TypeElement entityOf(TypeMirror type) {
        if (type instanceof WildcardType wildcard) {
            type = wildcard.getExtendsBound();
        }
        if (type instanceof DeclaredType declared && declared.asElement() instanceof TypeElement element && isEntity.test(element)) {
            return element;
        }
        return null;
    }

    /** A user type that {@code Client__adresse__ville} may navigate into; {@code null} for JDK types. */
    private static String navigableType(TypeMirror type) {
        if (type instanceof DeclaredType declared && declared.asElement() instanceof TypeElement element) {
            String name = element.getQualifiedName().toString();
            return name.startsWith("java.") || name.startsWith("javax.") ? null : name;
        }
        return null;
    }

    private Optional<TypeMirror> optionalArgument(TypeMirror type) {
        if (isType(type, "java.util.Optional") && type instanceof DeclaredType declared && declared.getTypeArguments().size() == 1) {
            return Optional.of(declared.getTypeArguments().get(0));
        }
        return Optional.empty();
    }

    private TypeMirror boxed(TypeMirror type) {
        return type.getKind().isPrimitive() ? types.boxedClass((javax.lang.model.type.PrimitiveType) type).asType() : type;
    }

    private static boolean isType(TypeMirror type, String qualifiedName) {
        return type instanceof DeclaredType declared
                && ((TypeElement) declared.asElement()).getQualifiedName().contentEquals(qualifiedName);
    }

    // ------------------------------------------------------------------ Lombok

    /**
     * Whether Lombok will generate a public getter ({@code lombok.Getter}) or setter
     * ({@code lombok.Setter}) for {@code field}: field-level annotation first, then
     * {@code @Getter}/{@code @Setter}, {@code @Data} or {@code @Value} on the class.
     */
    private static boolean lombok(TypeElement type, VariableElement field, String accessor) {
        Optional<Boolean> onField = lombokAccess(field, accessor);
        if (onField.isPresent()) {
            return onField.get();
        }
        Optional<Boolean> onType = lombokAccess(type, accessor);
        if (onType.isPresent()) {
            return onType.get();
        }
        boolean data = hasAnnotation(type, "lombok.Data");
        boolean value = hasAnnotation(type, "lombok.Value");
        return accessor.equals("lombok.Getter") ? data || value : data;
    }

    private static Optional<Boolean> lombokAccess(Element element, String accessor) {
        for (AnnotationMirror mirror : element.getAnnotationMirrors()) {
            if (qualifiedName(mirror).equals(accessor)) {
                for (Map.Entry<? extends ExecutableElement, ? extends AnnotationValue> e : mirror.getElementValues().entrySet()) {
                    if (e.getKey().getSimpleName().contentEquals("value")) {
                        return Optional.of(e.getValue().getValue().toString().equals("PUBLIC"));
                    }
                }
                return Optional.of(true);
            }
        }
        return Optional.empty();
    }

    private static String lombokGetter(String name, boolean primitiveBoolean) {
        if (!primitiveBoolean) {
            return "get" + Character.toUpperCase(name.charAt(0)) + name.substring(1);
        }
        if (name.length() > 2 && name.startsWith("is") && Character.isUpperCase(name.charAt(2))) {
            return name;
        }
        return "is" + Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    // ------------------------------------------------------------------ helpers

    private static ExecutableElement findMethod(List<ExecutableElement> methods, String name, int arity) {
        return methods.stream()
                .filter(m -> m.getKind() == ElementKind.METHOD)
                .filter(m -> m.getSimpleName().contentEquals(name))
                .filter(m -> m.getParameters().size() == arity)
                .filter(m -> m.getModifiers().contains(Modifier.PUBLIC) && !m.getModifiers().contains(Modifier.STATIC))
                .findFirst()
                .orElse(null);
    }

    private static String qualifiedName(AnnotationMirror mirror) {
        return ((TypeElement) mirror.getAnnotationType().asElement()).getQualifiedName().toString();
    }

    static boolean hasAnnotation(Element element, String qualifiedName) {
        return element.getAnnotationMirrors().stream()
                .anyMatch(m -> qualifiedName(m).contentEquals(qualifiedName));
    }
}
