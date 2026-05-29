package com.fakenews.system.support;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;

import java.io.Serializable;
import java.lang.annotation.Annotation;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.List;

public final class PersistenceCallbackSupport {

    private PersistenceCallbackSupport() {
    }

    public static <T> T prepareInsert(T entity) {
        invoke(entity, PrePersist.class, "prePersist");
        return entity;
    }

    public static <T> T prepareUpdate(T entity) {
        invoke(entity, PreUpdate.class, "preUpdate");
        return entity;
    }

    public static <T> void insert(BaseMapper<T> mapper, T entity) {
        mapper.insert(prepareInsert(entity));
    }

    public static <T> void updateById(BaseMapper<T> mapper, T entity) {
        mapper.updateById(prepareUpdate(entity));
    }

    public static <T> void insertBatch(BaseMapper<T> mapper, Collection<T> entities) {
        if (entities == null || entities.isEmpty()) {
            return;
        }
        for (T entity : entities) {
            insert(mapper, entity);
        }
    }

    public static <T> List<T> selectBatchIds(BaseMapper<T> mapper, Collection<? extends Serializable> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return mapper.selectBatchIds(ids);
    }

    private static void invoke(Object entity, Class<? extends Annotation> annotationType, String methodName) {
        if (entity == null) {
            return;
        }

        Method callbackMethod = findCallbackMethod(entity.getClass(), annotationType, methodName);
        if (callbackMethod == null) {
            return;
        }

        try {
            callbackMethod.setAccessible(true);
            callbackMethod.invoke(entity);
        } catch (IllegalAccessException | InvocationTargetException ex) {
            throw new IllegalStateException("Failed to invoke persistence callback: " + callbackMethod.getName(), ex);
        }
    }

    private static Method findCallbackMethod(
            Class<?> entityType,
            Class<? extends Annotation> annotationType,
            String methodName
    ) {
        for (Method method : entityType.getDeclaredMethods()) {
            if (method.getParameterCount() != 0) {
                continue;
            }
            if (method.isAnnotationPresent(annotationType) || methodName.equals(method.getName())) {
                return method;
            }
        }
        return null;
    }
}
