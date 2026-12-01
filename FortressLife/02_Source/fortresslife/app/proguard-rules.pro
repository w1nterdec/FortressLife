# kotlinx.serialization 自带 consumer rules，这里只补存档模型的兜底规则
-keepattributes *Annotation*, InnerClasses, Signature, RuntimeVisibleAnnotations
-keepclassmembers class com.fortresslife.foundlife.data.model.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.fortresslife.foundlife.data.model.**$$serializer { *; }
-keepclassmembers class com.fortresslife.foundlife.data.model.**$* {
    <fields>;
}

# 枚举序列化名依赖 @SerialName 注解，必须保留
-keepclassmembers enum com.fortresslife.foundlife.data.model.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# v2.0 P1：内容包（ContentBundle / SuggestionRuleDef / 枚举）同样由
# kotlinx.serialization 反射生成 serializer，release 开启 R8 后必须显式兜底。
# v1.0 只 keep 了 data.model.**，依赖 consumer rules 兜底 data.content.**，
# 一旦依赖升级或规则变化，内容包会在 release 包里静默变空（debug 包正常）。
-keepclassmembers class com.fortresslife.foundlife.data.content.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.fortresslife.foundlife.data.content.**$$serializer { *; }
-keepclassmembers class com.fortresslife.foundlife.data.content.**$* {
    <fields>;
}
-keepclassmembers enum com.fortresslife.foundlife.data.content.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
