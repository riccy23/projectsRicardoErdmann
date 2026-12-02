/*
 * list.h
 *
 * Definition of the represenation of a list.
 *
 */

#ifndef LIST_H

#define LIST_H

typedef struct list {
    void *head; //pointer to the data of the list, could be any datatype
    struct list *tail; //pointer to the next element of the list
} List;

List * list_append(void * head, List * tail); //function to append a new element to the list

#endif /* end of include guard: LIST_H */
