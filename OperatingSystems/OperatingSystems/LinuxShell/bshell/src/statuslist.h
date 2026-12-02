#ifndef STATUSLIST_H

#define STATUSLIST_H

#include <unistd.h>
#include <sys/types.h>


//implented as a doubly linked list
typedef struct statuslist {
    struct statuslist *next; //pointer to the next element of the list
    struct statuslist *prev; //pointer to the previous element of the list
    
    pid_t pid; //Process ID of the respective process
    pid_t pgid; // Processgroup ID
    int status; //Current status of the process
    char* prog; //Name of the running programm
} StatusList;


void sl_add_process(pid_t pid, pid_t pgid, char* prog); //function for adding a element (process) to the statuslist
void sl_del_process(pid_t pid); //function for removing a element (process) from the stauslist
void sl_update(); //function for getting rid of all the terminated processes  @deprecated
void sl_print(); //function for printing the list when status-cmd is called
void sl_correct_status(pid_t pid, int new_status); //function for correction/changing the status of a certain process 

void sl_refresh_statuses();//just update status without delteting
void sl_remove_terminated(); //remove terminated process from list



#endif /* end of include guard: STATUSLIST_H */
