package com.example.data.repository

import com.example.data.dao.IdeaDao
import com.example.data.model.Idea
import kotlinx.coroutines.flow.Flow

class IdeaRepository(private val ideaDao: IdeaDao) {
    val allIdeas: Flow<List<Idea>> = ideaDao.getAllIdeas()

    suspend fun getIdeaById(id: Int): Idea? {
        return ideaDao.getIdeaById(id)
    }

    suspend fun insertIdea(idea: Idea): Long {
        return ideaDao.insertIdea(idea)
    }

    suspend fun updateIdea(idea: Idea) {
        ideaDao.updateIdea(idea)
    }

    suspend fun deleteIdea(idea: Idea) {
        ideaDao.deleteIdea(idea)
    }

    suspend fun deleteIdeaById(id: Int) {
        ideaDao.deleteIdeaById(id)
    }
}
