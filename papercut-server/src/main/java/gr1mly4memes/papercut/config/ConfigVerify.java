package gr1mly4memes.papercut.config;

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public interface ConfigVerify<E> extends ConfigConvert<E> {

    default String check(E old, E value) {
        return null;
    }

    default List<String> valueSuggest() {
        return List.of("<value>");
    }

    default void runAfterLoader(E value) {
    }

    class BooleanConfigVerify implements ConfigVerify<Boolean> {
        @Override
        public Boolean convert(String value) {
            if (value == null) {
                throw new IllegalArgumentException("Boolean value is null");
            }
            String normalized = value.trim().toLowerCase(Locale.ROOT);
            if (normalized.equals("true")) {
                return true;
            }
            if (normalized.equals("false")) {
                return false;
            }
            throw new IllegalArgumentException("Expected true or false, got '" + value + "'");
        }

        @Override
        public List<String> valueSuggest() {
            return List.of("false", "true");
        }
    }

    class IntConfigVerify implements ConfigVerify<Integer> {
        @Override
        public Integer convert(String value) {
            if (value == null) {
                throw new IllegalArgumentException("Integer value is null");
            }
            return Integer.valueOf(value.trim());
        }
    }

    class StringConfigVerify implements ConfigVerify<String> {
        @Override
        public String convert(String value) {
            return value;
        }
    }

    class DoubleConfigVerify implements ConfigVerify<Double> {
        @Override
        public Double convert(String value) {
            if (value == null) {
                throw new IllegalArgumentException("Double value is null");
            }
            double parsed = Double.parseDouble(value.trim());
            if (!Double.isFinite(parsed)) {
                throw new IllegalArgumentException("Double value must be finite");
            }
            return parsed;
        }
    }

    class ListConfigVerify implements ConfigVerify<List<?>> {
        @Override
        public List<?> convert(String value) {
            throw new IllegalArgumentException("List values are not supported");
        }
    }

    abstract class EnumConfigVerify<E extends Enum<E>> implements ConfigVerify<E> {
        private final Class<E> enumClass;
        private final List<String> enumValues;

        @SuppressWarnings("unchecked")
        public EnumConfigVerify() {
            this.enumClass = (Class<E>) resolveEnumClass(getClass());
            List<String> values = new ArrayList<>();
            for (E constant : this.enumClass.getEnumConstants()) {
                values.add(constant.name().toLowerCase(Locale.ROOT));
            }
            this.enumValues = List.copyOf(values);
        }

        private static Class<?> resolveEnumClass(Class<?> concreteClass) {
            Map<TypeVariable<?>, Type> typeArguments = new HashMap<>();
            Class<?> current = concreteClass;

            while (current != null && current != Object.class) {
                Type genericSuperclass = current.getGenericSuperclass();
                if (genericSuperclass instanceof ParameterizedType parameterizedType) {
                    if (!(parameterizedType.getRawType() instanceof Class<?> rawClass)) {
                        break;
                    }
                    Type[] actualArguments = parameterizedType.getActualTypeArguments();
                    TypeVariable<?>[] parameters = rawClass.getTypeParameters();
                    for (int i = 0; i < parameters.length && i < actualArguments.length; i++) {
                        typeArguments.put(parameters[i], resolveType(actualArguments[i], typeArguments));
                    }

                    if (rawClass == EnumConfigVerify.class) {
                        Type enumType = resolveType(actualArguments[0], typeArguments);
                        if (enumType instanceof Class<?> enumClass && enumClass.isEnum()) {
                            return enumClass;
                        }
                        throw new IllegalStateException("Enum verifier must declare a concrete enum type");
                    }
                    current = rawClass;
                } else if (genericSuperclass instanceof Class<?> superclass) {
                    current = superclass;
                } else {
                    break;
                }
            }
            throw new IllegalStateException("Enum verifier must declare its enum type");
        }

        private static Type resolveType(Type type, Map<TypeVariable<?>, Type> typeArguments) {
            Type resolved = type;
            Set<Type> visited = new HashSet<>();
            while (resolved instanceof TypeVariable<?> variable && typeArguments.containsKey(variable)
                    && visited.add(resolved)) {
                Type next = typeArguments.get(variable);
                if (next == resolved) {
                    break;
                }
                resolved = next;
            }
            return resolved;
        }

        @Override
        public E convert(String value) {
            if (value == null) {
                throw new IllegalArgumentException("Enum value is null");
            }
            String normalized = value.trim();
            for (E constant : this.enumClass.getEnumConstants()) {
                if (constant.name().equalsIgnoreCase(normalized)) {
                    return constant;
                }
            }
            throw new IllegalArgumentException("Unknown " + this.enumClass.getSimpleName() + " value: " + value);
        }

        @Override
        public List<String> valueSuggest() {
            return this.enumValues;
        }
    }
}
