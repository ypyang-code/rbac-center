package com.yy.rbac.permission;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface PermissionMapper {

    @Select("""
            select distinct r.code
            from sys_resource r
            join sys_role_resource rr on rr.resource_id = r.id
            join sys_user_role ur on ur.role_id = rr.role_id
            where ur.user_id = #{userId}
              and r.code is not null
              and r.code <> ''
            """)
    List<String> selectCodesByUserId(@Param("userId") Long userId);

    @Select("select distinct user_id from sys_user_role where role_id = #{roleId}")
    List<Long> selectUserIdsByRoleId(@Param("roleId") Long roleId);
}
