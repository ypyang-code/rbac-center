package com.yy.rbac.permission;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface PermissionMapper {

    /**
     * 用户权限 = 自身角色 + 所有祖先角色（RBAC1 单继承）。
     * 递归 CTE 向上找父角色，depth < 10 兜底，防止脏数据成环时无限递归。
     */
    @Select("""
            with recursive role_tree as (select r.id, r.parent_id, 0 as depth
                                         from sys_role r
                                                  join sys_user_role ur on ur.role_id = r.id
                                         where ur.user_id = #{userId}
                                         union all
                                         select r.id, r.parent_id, rt.depth + 1
                                         from sys_role r
                                                  join role_tree rt on r.id = rt.parent_id
                                         where rt.depth < 10)
            select distinct res.code
            from role_tree rt
                     join sys_role_resource rr on rr.role_id = rt.id
                     join sys_resource res on res.id = rr.resource_id
            where res.code is not null
              and res.code <> ''
            """)
    List<String> selectCodesByUserId(@Param("userId") Long userId);

    /**
     * 角色及其所有子孙角色下的用户：改父角色/改资源后要级联清缓存。
     */
    @Select("""
            with recursive sub as (select id, 0 as depth
                                   from sys_role
                                   where id = #{roleId}
                                   union all
                                   select r.id, s.depth + 1
                                   from sys_role r
                                            join sub s on r.parent_id = s.id
                                   where s.depth < 10)
            select distinct ur.user_id
            from sys_user_role ur
                     join sub on ur.role_id = sub.id
            """)
    List<Long> selectUserIdsByRoleId(@Param("roleId") Long roleId);
}
