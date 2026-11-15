package com.yy.rbac.resource;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_resource")
public class SysResource {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long parentId;

    /** 权限标识，如 system:user:list；注解鉴权以后按它匹配。 */
    private String code;

    private String name;

    /** 1 菜单 2 按钮 3 接口 */
    private Integer type;

    private String path;

    private String method;

    private Integer sort;

    private Integer status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
