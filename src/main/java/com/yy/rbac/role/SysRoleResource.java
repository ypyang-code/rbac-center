package com.yy.rbac.role;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@TableName("sys_role_resource")
public class SysRoleResource {

    private Long roleId;

    private Long resourceId;
}
