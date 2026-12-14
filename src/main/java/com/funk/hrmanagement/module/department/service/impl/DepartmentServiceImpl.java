package com.funk.hrmanagement.module.department.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.funk.hrmanagement.common.exception.BusinessException;
import com.funk.hrmanagement.module.department.dto.DepartmentCreateDTO;
import com.funk.hrmanagement.module.department.dto.DepartmentUpdateDTO;
import com.funk.hrmanagement.module.department.entity.Department;
import com.funk.hrmanagement.module.department.mapper.DepartmentMapper;
import com.funk.hrmanagement.module.department.service.DepartmentService;
import com.funk.hrmanagement.module.department.vo.DepartmentTreeVO;
import com.funk.hrmanagement.module.employee.entity.Employee;
import com.funk.hrmanagement.module.employee.mapper.EmployeeMapper;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class DepartmentServiceImpl implements DepartmentService {
    private final DepartmentMapper departmentMapper;
    private final EmployeeMapper employeeMapper;

    @Override
    @CacheEvict(value = "departmentTree", allEntries = true)
    public void createDepartment(DepartmentCreateDTO dto) {
        if(dto.getParentId()!=null&&dto.getParentId()!=0){
            Department department = departmentMapper.selectById(dto.getParentId());
            if(department==null){
                throw new BusinessException("父节点不存在");
            }
        }

        Long count=departmentMapper.selectCount(new LambdaQueryWrapper<Department>().eq(Department::getDeptCode,dto.getDeptCode()));
        if(count>0){
            throw new BusinessException("部门编号已存在");
        }

        departmentMapper.insert(toEntity(dto));
        log.info("部门创建成功: deptCode={}, deptName={}", dto.getDeptCode(), dto.getDeptName());
    }

    @Override
    @CacheEvict(value = "departmentTree", allEntries = true)
    public void updateDepartment(Long id,DepartmentUpdateDTO dto) {
        Department department = departmentMapper.selectById(id);
        if(department==null){
            throw new BusinessException("部门不存在");
        }

        department.setDeptName(dto.getDeptName());
        assertActiveEmployee(dto.getLeaderId(), "部门负责人");
        department.setLeaderId(dto.getLeaderId());
        if (dto.getSortOrder() != null) {
            department.setSortOrder(dto.getSortOrder());
        }
        if (dto.getStatus() != null) {
            department.setStatus(dto.getStatus());
        }
        departmentMapper.updateById(department);
        // updateById 会跳过 null，清空负责人时必须显式写入
        departmentMapper.update(null, new LambdaUpdateWrapper<Department>()
                .eq(Department::getId, id)
                .set(Department::getLeaderId, dto.getLeaderId()));
        log.info("部门更新成功: id={}, deptName={}, leaderId={}", id, dto.getDeptName(), dto.getLeaderId());
    }

    @Override
    @CacheEvict(value = "departmentTree", allEntries = true)
    public void deleteDepartment(Long id) {
        Department department = departmentMapper.selectById(id);
        if(department==null){
            throw new BusinessException("部门不存在");
        }

        Long count=departmentMapper.selectCount(new LambdaQueryWrapper<Department>().eq(Department::getParentId,id));
        if(count>0){
            throw new BusinessException("存在子部门，无法删除");
        }

        departmentMapper.deleteById(id);
        log.info("部门删除成功: id={}", id);
    }

    @Override
    @Cacheable(value = "departmentTree")
    public List<DepartmentTreeVO> listTree() {
        log.debug("从数据库加载部门树");
        List<Department> departments=departmentMapper.selectList(new LambdaQueryWrapper<Department>().orderByAsc(Department::getSortOrder));
        List<DepartmentTreeVO> tree = buildTree(departments);
        fillLeaderNames(tree, leaderNameMap(departments));
        return tree;
    }

    @Override
    public DepartmentTreeVO getById(Long id) {
        if(id==null){
            throw new BusinessException("id属性为空");
        }
        Department department=departmentMapper.selectById(id);
        if(department==null){
            throw new BusinessException("部门不存在");
        }
        DepartmentTreeVO vo = toTreeVO(department);
        if (department.getLeaderId() != null) {
            Employee leader = employeeMapper.selectById(department.getLeaderId());
            if (leader != null) {
                vo.setLeaderName(leader.getName());
            }
        }
        return vo;
    }

    private DepartmentTreeVO toTreeVO(Department department){
        return getDepartmentTreeVO(department);
    }

    private DepartmentTreeVO getDepartmentTreeVO(Department department) {
        DepartmentTreeVO departmentTreeVO=new DepartmentTreeVO();
        departmentTreeVO.setId(department.getId());
        departmentTreeVO.setParentId(department.getParentId());
        departmentTreeVO.setDeptName(department.getDeptName());
        departmentTreeVO.setDeptCode(department.getDeptCode());
        departmentTreeVO.setSortOrder(department.getSortOrder());
        departmentTreeVO.setStatus(department.getStatus());
        departmentTreeVO.setLeaderId(department.getLeaderId());
        departmentTreeVO.setChildren(new ArrayList<>());
        return departmentTreeVO;
    }

    private Department toEntity(DepartmentCreateDTO dto) {
        Department department = new Department();
        department.setParentId(dto.getParentId()!=null ? dto.getParentId() : 0L );
        department.setDeptCode(dto.getDeptCode());
        assertActiveEmployee(dto.getLeaderId(), "部门负责人");
        department.setDeptName(dto.getDeptName());
        department.setLeaderId(dto.getLeaderId());
        department.setSortOrder(dto.getSortOrder()!=null ? dto.getSortOrder() : 0);
        department.setStatus(dto.getStatus()!=null ? dto.getStatus() : 1);
        return department;
    }

    private List<DepartmentTreeVO> buildTree(List<Department> departments) {
        List<DepartmentTreeVO> voList= departments.stream().map(dept -> {
            return getDepartmentTreeVO(dept);
        }).toList();

        Map<Long,DepartmentTreeVO> voMap=voList.stream().collect(Collectors.toMap(DepartmentTreeVO::getId,v->v));

        List<DepartmentTreeVO> tree=new ArrayList<>();
        for(Department department:departments){
            DepartmentTreeVO current=voMap.get(department.getId());
            if(department.getParentId()==null || department.getParentId()==0){
                tree.add(current);
            }else{
                DepartmentTreeVO parent=voMap.get(department.getParentId());
                if(parent!=null){
                    parent.getChildren().add(current);
                }
            }
        }
        return tree;
    }

    private void assertActiveEmployee(Long employeeId, String label) {
        if (employeeId == null) {
            return;
        }
        Employee employee = employeeMapper.selectById(employeeId);
        if (employee == null) {
            throw new BusinessException(label + "不存在");
        }
        Integer status = employee.getStatus();
        if (status != null && (status == 3 || status == 4)) {
            throw new BusinessException(label + "须为在职或试用员工");
        }
    }

    private Map<Long, String> leaderNameMap(List<Department> departments) {
        Set<Long> leaderIds = departments.stream()
                .map(Department::getLeaderId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (leaderIds.isEmpty()) {
            return Map.of();
        }
        return employeeMapper.selectBatchIds(leaderIds).stream()
                .collect(Collectors.toMap(Employee::getId, Employee::getName, (a, b) -> a));
    }

    private void fillLeaderNames(List<DepartmentTreeVO> nodes, Map<Long, String> names) {
        if (nodes == null) {
            return;
        }
        for (DepartmentTreeVO node : nodes) {
            if (node.getLeaderId() != null) {
                node.setLeaderName(names.get(node.getLeaderId()));
            }
            fillLeaderNames(node.getChildren(), names);
        }
    }
}
