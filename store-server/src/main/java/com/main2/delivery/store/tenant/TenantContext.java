package com.main2.delivery.store.tenant;

import java.util.regex.Pattern;

public final class TenantContext {

    private static final ThreadLocal<CurrentTenant> CURRENT = new ThreadLocal<>();

    // 표 이름은 개발자가 코드에 적는 고정값만 (영문 소문자 밑줄)
    private static final Pattern TABLE_PATTERN = Pattern.compile("[a-z_]+");

    private TenantContext(){
    }

    public static void set(CurrentTenant tenant){
        CURRENT.set(tenant);
    }

    // 비어있으면 예외: 매장을 정하지 않은 채 쿼리가 나가는 것을 막음
    public static CurrentTenant get(){
        CurrentTenant tenant = CURRENT.get();
        if(tenant==null){
            throw new IllegalStateException("현재 매장이 지정되지 않았습니다.");
        }
        return tenant;
    }

    public static boolean isSet(){
        return CURRENT.get() != null;
    }

    public static void clear(){
        CURRENT.remove();
    }

    // 요청 밖(이벤트 스케쥴러)에서 특정 매장으로 잠깐 일할 때, 끝나면 이전 상태로 되돌림
    public static void run(CurrentTenant tenant, Runnable task){
        CurrentTenant previous = CURRENT.get();
        CURRENT.set(tenant);
        try{
            task.run();
        } finally{
            if(previous == null){
                CURRENT.remove();
            } else {
                CURRENT.set(previous);
            }
        }
    }

    // run 과 같고 결과를 돌려줌
    public static <T> T call(CurrentTenant tenant, java.util.function.Supplier<T> task){
        CurrentTenant previous = CURRENT.get();
        CURRENT.set(tenant);
        try{
            return task.get();
        } finally{
            if(previous == null){
                CURRENT.remove();
            } else {
                CURRENT.set(previous);
            }
        }
    }

    // 현재 매장 스키마의 표 이름. SQL의 FROM INSERT INTO UPDATE 자리에 넣는다
    // 예) table("ingredient") -> `ddip_store_12`.`ingredient`
    public static String table(String tableName){
        if (tableName == null || !TABLE_PATTERN.matcher(tableName).matches()){
            throw new IllegalArgumentException("잘못된 표 이름: " + tableName);
        }
        return "`" + get().schemaName() + "`.`" + tableName + "`";
    }
}
