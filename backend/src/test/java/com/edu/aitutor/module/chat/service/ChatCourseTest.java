package com.edu.aitutor.module.chat.service;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.module.chat.dto.ChatSessionCreateRequest;
import com.edu.aitutor.module.chat.entity.ChatSession;
import com.edu.aitutor.module.chat.mapper.ChatMessageMapper;
import com.edu.aitutor.module.chat.mapper.ChatSessionMapper;
import com.edu.aitutor.module.chat.mapper.CourseKnowledgeBaseMapper;
import com.edu.aitutor.module.chat.mapper.CourseKnowledgeBaseMapper.CourseOption;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ChatCourseTest {
    @Mock CourseKnowledgeBaseMapper courses;
    @Mock ChatSessionMapper sessions;
    @Mock ChatMessageMapper messages;
    @InjectMocks ChatService chat;
    @InjectMocks ChatInternalService internal;

    private ChatSession ownedSession() {
        ChatSession session = new ChatSession();
        session.setUserId(8L);
        session.setCourseId(7L);
        session.setKbId(42L);
        when(sessions.findById(1L)).thenReturn(session);
        return session;
    }

    @Test
    void createUsesOnlyAuthorizedCourseBinding() {
        ChatSessionCreateRequest request = new ChatSessionCreateRequest();
        request.setSceneType(3);
        request.setKbId(999L);
        assertNull(chat.createSession(8L, request).get("kbId"));
        request.setCourseId(7L);
        when(courses.findAvailable(8L, 7L))
                .thenReturn(new CourseOption("7", "数据结构", null, null, "42", true));
        assertEquals("42", chat.createSession(8L, request).get("kbId"));
    }

    @Test
    void inaccessibleCourseCannotBeLookedUpCreatedOrSwitchedTo() {
        ownedSession();
        ChatSessionCreateRequest request = new ChatSessionCreateRequest();
        request.setCourseId(10L);
        assertThrows(BusinessException.class, () -> chat.findCourseKb(8L, 10L));
        assertThrows(BusinessException.class, () -> chat.createSession(8L, request));
        assertThrows(BusinessException.class, () -> chat.switchCourseKb(1L, 8L, 10L));
        verify(sessions, never()).insert(any());
        verify(sessions, never()).updateCourseAndKb(any(), any(), any());
    }

    @Test
    void courseWithoutLibraryAndClearingCourseBothClearBinding() {
        ownedSession();
        when(courses.findAvailable(8L, 9L))
                .thenReturn(new CourseOption("9", "高等数学", null, null, null, false));
        chat.switchCourseKb(1L, 8L, 9L);
        verify(sessions).updateCourseAndKb(1L, 9L, null);
        chat.switchCourseKb(1L, 8L, null);
        verify(sessions).updateCourseAndKb(1L, null, null);
    }

    @Test
    void retrievalRequiresMatchingCurrentBindingAndMembership() {
        ownedSession();
        when(courses.findAvailable(8L, 7L))
                .thenReturn(new CourseOption("7", "数据结构", null, null, "42", true))
                .thenReturn(new CourseOption("7", "数据结构", null, null, "43", true))
                .thenReturn(null);
        assertEquals("42", internal.loadContext(1L, 8L).getKbId());
        assertNull(internal.loadContext(1L, 8L).getKbId());
        assertNull(internal.loadContext(1L, 8L).getKbId());
    }
}
