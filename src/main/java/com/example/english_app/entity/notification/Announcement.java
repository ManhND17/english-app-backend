package com.example.english_app.entity.notification;

import com.example.english_app.entity.course.Assignment;
import com.example.english_app.entity.course.Course;
import com.example.english_app.entity.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/** One announcement or assignment reminder as it was sent; the recipients got ordinary notifications. */
@Entity
@Table(name = "announcements")
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Announcement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sender_id", nullable = false)
    private User sender;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private Kind kind;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private Audience audience;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "course_id")
    private Course course;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assignment_id")
    private Assignment assignment;

    @Column(nullable = false, length = 300)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String body;

    @Column(name = "recipient_count", nullable = false)
    private int recipientCount;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public enum Kind {
        /** A free-form message about an event, a schedule change... */
        ANNOUNCEMENT,
        /** A reminder to submit one assignment, sent to the students who have not submitted it. */
        ASSIGNMENT_REMINDER
    }

    /** Who it went to. The ALL_* audiences are for admins; teachers reach their own courses only. */
    public enum Audience {
        ALL_STUDENTS,
        ALL_TEACHERS,
        ALL_USERS,
        /** The ACTIVE students of one course. */
        COURSE,
        /** Students picked one by one (an assignment reminder to part of the course). */
        SELECTED_STUDENTS,
        /** Users an admin picked by hand: one person or a group, any role. */
        SELECTED_USERS
    }
}
