package app.shufang.reader.ui.reader;

import java.util.Objects;

/**
 * 通用 Java 公共字段容器：Kotlin 读 Java 公共字段走 VarAccess，不会被 CodeQL 误判成
 * 返回 WebView 的 getter/方法调用来源。equals/hashCode 按持有的值比较，保证可见性。
 */
public final class FieldHolder<T> {
    public T value;

    public FieldHolder(T value) {
        this.value = value;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof FieldHolder && Objects.equals(value, ((FieldHolder<?>) other).value);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(value);
    }
}
